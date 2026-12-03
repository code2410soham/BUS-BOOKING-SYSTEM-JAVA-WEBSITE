package com.aeroline.controller;

import com.aeroline.model.*;
import com.aeroline.service.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;
    private final BusService busService;
    private final UserService userService;
    private final TicketService ticketService;
    private final WhatsAppService whatsAppService;
    private final EmailService emailService;
    private final AuditService auditService;

    public BookingController(BookingService bookingService, BusService busService,
            UserService userService, TicketService ticketService,
            WhatsAppService whatsAppService, EmailService emailService,
            AuditService auditService) {
        this.bookingService = bookingService;
        this.busService = busService;
        this.userService = userService;
        this.ticketService = ticketService;
        this.whatsAppService = whatsAppService;
        this.emailService = emailService;
        this.auditService = auditService;
    }

    // POST /api/bookings – create booking (Customer, or Operator/Admin on behalf of
    // a customer)
    @PostMapping
    public ResponseEntity<?> createBooking(@RequestBody BookingRequest req,
            Authentication auth) {
        String role = extractRole(auth);
        if ("OPERATOR".equals(role)) {
            TemporalService.CutoffResult opCheck = TemporalService.isRoleAuthorizedNow("OPERATOR");
            if (!opCheck.allowed()) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", opCheck.reason()));
            }
        }

        String bookingOwner = auth.getName();
        if (("OPERATOR".equals(role) || "ADMIN".equals(role))
                && req.customerUsername() != null && !req.customerUsername().isBlank()) {
            bookingOwner = req.customerUsername().trim();
        }

        List<Passenger> passengers = new ArrayList<>();
        if (req.passengers() != null) {
            for (PassengerDto p : req.passengers()) {
                char gender = (p.gender() == null || p.gender().isEmpty()) ? 'O' : p.gender().charAt(0);
                passengers.add(new Passenger(p.name(), p.age(), gender));
            }
        }

        BookingService.BookingOutcome outcome = bookingService.createBookingWithOutcome(
                bookingOwner, req.busId(), req.date(),
                req.seatNumbers(), passengers, req.paymentMethod());

        if (!outcome.success()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", outcome.error()));
        }

        Booking bk = outcome.booking();
        auditService.log(auth.getName(), role, "BOOKING_CREATED",
                bk.bookingId + " PNR=" + bk.pnr + " Bus=" + bk.busId + " Date=" + bk.date);

        Bus bus = busService.findById(bk.busId).orElse(null);
        User user = userService.findByUsername(bk.username).orElse(null);
        if (bus != null && user != null) {
            ticketService.generateHtmlTicket(bk, bus, user);
            final Booking finalBk = bk;
            final Bus finalBus = bus;
            final User finalUser = user;
            emailService.sendAsync(() -> emailService.sendBookingConfirmation(finalUser, finalBk, finalBus));
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(bk);
    }

    // GET /api/bookings/my
    @GetMapping("/my")
    public ResponseEntity<?> myBookings(Authentication auth) {
        return ResponseEntity.ok(bookingService.getBookingsByUser(auth.getName()));
    }

    // GET /api/bookings/stats/my – travel stats & loyalty points
    @GetMapping("/stats/my")
    public ResponseEntity<?> myStats(Authentication auth) {
        return ResponseEntity.ok(bookingService.getPassengerStats(auth.getName()));
    }

    // GET /api/bookings/pnr/{pnr} – public PNR lookup
    @GetMapping("/pnr/{pnr}")
    public ResponseEntity<?> lookupPnr(@PathVariable String pnr) {
        return bookingService.getBookingByPnr(pnr)
                .map(bk -> {
                    Bus bus = busService.findById(bk.busId).orElse(null);
                    Map<String, Object> resp = new LinkedHashMap<>();
                    resp.put("pnr", bk.pnr);
                    resp.put("bookingId", bk.bookingId);
                    resp.put("status", bk.status);
                    resp.put("paymentStatus", bk.paymentStatus);
                    resp.put("date", bk.date);
                    resp.put("busId", bk.busId);
                    resp.put("busName", bus != null ? bus.busName : "");
                    resp.put("source", bus != null ? bus.source : "");
                    resp.put("destination", bus != null ? bus.destination : "");
                    resp.put("depTime", bus != null ? bus.depTime : "");
                    resp.put("seatNumbers", bk.seatNumbers);
                    resp.put("passengerCount", bk.passengers.size());
                    return ResponseEntity.ok(resp);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    // GET /api/bookings/{bookingId}
    @GetMapping("/{bookingId}")
    public ResponseEntity<?> getOne(@PathVariable String bookingId, Authentication auth) {
        return bookingService.getBookingById(bookingId)
                .map(bk -> {
                    String role = extractRole(auth);
                    if (!"ADMIN".equals(role) && !"OPERATOR".equals(role)
                            && !bk.username.equalsIgnoreCase(auth.getName())) {
                        return ResponseEntity.status(HttpStatus.FORBIDDEN).<Object>build();
                    }
                    return ResponseEntity.ok(bk);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    // GET /api/bookings (admin/operator)
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ResponseEntity<?> allBookings() {
        return ResponseEntity.ok(bookingService.getAllBookings());
    }

    // GET /api/bookings/{bookingId}/refund-preview
    @GetMapping("/{bookingId}/refund-preview")
    public ResponseEntity<?> refundPreview(@PathVariable String bookingId, Authentication auth) {
        String role = extractRole(auth);
        return ResponseEntity.ok(bookingService.previewCancellation(bookingId, auth.getName(), role));
    }

    // POST /api/bookings/{bookingId}/cancel
    @PostMapping("/{bookingId}/cancel")
    public ResponseEntity<?> cancel(@PathVariable String bookingId,
            @RequestBody(required = false) CancelRequest req,
            Authentication auth) {
        String role = extractRole(auth);
        String reason = req != null ? req.reason() : "Customer request";

        CancellationRecord cr = bookingService.cancelBooking(bookingId, auth.getName(), role, reason);
        if (cr == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error",
                            "Cancellation prohibited. Cancellations close 2 hours before departure, or booking is already cancelled."));
        }
        auditService.log(auth.getName(), role, "BOOKING_CANCELLED",
                bookingId + " Refund=" + cr.refundAmount);
        bookingService.getBookingById(bookingId).ifPresent(bk -> {
            User user = userService.findByUsername(bk.username).orElse(null);
            Bus bus = busService.findById(bk.busId).orElse(null);
            if (user != null) {
                emailService.sendAsync(() -> emailService.sendCancellationNotification(user, bk, bus, cr));
            }
        });
        return ResponseEntity.ok(cr);
    }

    // POST /api/bookings/{bookingId}/reschedule
    @PostMapping("/{bookingId}/reschedule")
    public ResponseEntity<?> reschedule(@PathVariable String bookingId,
            @RequestBody RescheduleRequest req,
            Authentication auth) {
        String role = extractRole(auth);
        BookingService.RescheduleOutcome outcome = bookingService.rescheduleBooking(
                bookingId, req.newDate(), req.seatNumbers(), auth.getName(), role);
        if (!outcome.success()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", outcome.error()));
        }
        Booking updated = outcome.booking();
        Bus bus = busService.findById(updated.busId).orElse(null);
        User user = userService.findByUsername(updated.username).orElse(null);
        if (bus != null && user != null) {
            ticketService.generateHtmlTicket(updated, bus, user);
            final Bus finalBus = bus;
            final User finalUser = user;
            emailService.sendAsync(() -> emailService.sendRescheduleConfirmation(finalUser, updated, finalBus));
        }
        auditService.log(auth.getName(), role, "BOOKING_RESCHEDULED",
                bookingId + " NewDate=" + updated.date + " Seats=" + updated.seatNumbers);
        return ResponseEntity.ok(updated);
    }

    // GET /api/bookings/payments/my
    @GetMapping("/payments/my")
    public ResponseEntity<?> myPayments(Authentication auth) {
        return ResponseEntity.ok(bookingService.getPaymentsByUser(auth.getName()));
    }

    // GET /api/bookings/cancellations/my
    @GetMapping("/cancellations/my")
    public ResponseEntity<?> myCancellations(Authentication auth) {
        return ResponseEntity.ok(bookingService.getCancellationsByUser(auth.getName()));
    }

    private String extractRole(Authentication auth) {
        return auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", ""))
                .findFirst().orElse("CUSTOMER");
    }

    public record BookingRequest(String busId, String date, List<Integer> seatNumbers,
            List<PassengerDto> passengers, String paymentMethod,
            String customerUsername) {
    }

    public record PassengerDto(String name, int age, String gender) {
    }

    public record CancelRequest(String reason) {
    }

    public record RescheduleRequest(String newDate, List<Integer> seatNumbers) {
    }
}
