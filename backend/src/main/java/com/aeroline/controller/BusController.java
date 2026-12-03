package com.aeroline.controller;

import com.aeroline.model.Booking;
import com.aeroline.model.Bus;
import com.aeroline.model.User;
import com.aeroline.service.AuditService;
import com.aeroline.service.BookingService;
import com.aeroline.service.BusService;
import com.aeroline.service.EmailService;
import com.aeroline.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@RestController
@RequestMapping("/api/buses")
public class BusController {

    private final BusService busService;
    private final BookingService bookingService;
    private final UserService userService;
    private final EmailService emailService;
    private final AuditService auditService;

    public BusController(BusService busService, BookingService bookingService,
                         UserService userService, EmailService emailService, AuditService auditService) {
        this.busService     = busService;
        this.bookingService = bookingService;
        this.userService    = userService;
        this.emailService   = emailService;
        this.auditService   = auditService;
    }

    // GET /api/buses/search?from=&to=&date= (public)
    @GetMapping("/search")
    public ResponseEntity<?> search(@RequestParam(required = false) String from,
                                     @RequestParam(required = false) String to,
                                     @RequestParam(required = false) String date) {
        return ResponseEntity.ok(busService.search(from, to, date));
    }

    // GET /api/buses/cities (public – for autocomplete)
    @GetMapping("/cities")
    public ResponseEntity<?> cities() {
        return ResponseEntity.ok(Map.of(
                "sources",      busService.getDistinctSources(),
                "destinations", busService.getDistinctDestinations()
        ));
    }

    // GET /api/buses/{busId} (public)
    @GetMapping("/{busId}")
    public ResponseEntity<?> getOne(@PathVariable String busId) {
        return busService.findById(busId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // GET /api/buses/{busId}/seats?date= (public)
    @GetMapping("/{busId}/seats")
    public ResponseEntity<?> getSeats(@PathVariable String busId,
                                       @RequestParam String date) {
        return busService.findById(busId).map(bus -> {
            Set<Integer> occupied = bookingService.getOccupiedSeats(busId, date);
            return ResponseEntity.ok(Map.of(
                    "busId",      busId,
                    "totalSeats", bus.totalSeats,
                    "occupied",   occupied,
                    "date",       date
            ));
        }).orElse(ResponseEntity.notFound().build());
    }

    // GET /api/buses (admin/operator)
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ResponseEntity<?> getAll() {
        return ResponseEntity.ok(busService.findAll());
    }

    // GET /api/buses/booking-counts (admin/operator)
    @GetMapping("/booking-counts")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ResponseEntity<?> bookingCounts() {
        return ResponseEntity.ok(busService.getBookingCountsByBus());
    }

    // POST /api/buses (admin)
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> create(@RequestBody CreateBusRequest req, Authentication auth) {
        Bus bus = busService.create(req.busName(), req.busType(), req.source(), req.destination(),
                req.depTime(), req.arrTime(), req.fare(), req.totalSeats(),
                req.stops(), req.operationalDays());
        auditService.log(auth != null ? auth.getName() : "admin", "ADMIN", "BUS_CREATED",
                bus.busId + " (" + bus.source + " -> " + bus.destination + ")");
        return ResponseEntity.status(201).body(bus);
    }

    // PUT /api/buses/{busId} (admin)
    @PutMapping("/{busId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> update(@PathVariable String busId,
                                     @RequestBody UpdateBusRequest req,
                                     Authentication auth) {
        Optional<Bus> prevOpt = busService.findById(busId);
        String prevStatus = prevOpt.map(b -> b.status).orElse("");
        String prevDep = prevOpt.map(b -> b.depTime).orElse("");

        return busService.update(busId, req.busName(), req.busType(), req.source(), req.destination(),
                        req.depTime(), req.arrTime(), req.fare(), req.totalSeats(), req.status(),
                        req.stops(), req.operationalDays())
                .map(b -> {
                    auditService.log(auth != null ? auth.getName() : "admin", "ADMIN", "BUS_UPDATED",
                            b.busId + " status=" + b.status);
                    boolean statusAlert = !b.status.equalsIgnoreCase(prevStatus)
                            && ("DELAYED".equalsIgnoreCase(b.status) || "CANCELLED".equalsIgnoreCase(b.status) || "INACTIVE".equalsIgnoreCase(b.status));
                    boolean timeChanged = !b.depTime.equalsIgnoreCase(prevDep);
                    if (statusAlert || timeChanged) {
                        notifyAffectedPassengers(b, statusAlert ? b.status : "SCHEDULE_UPDATED",
                                statusAlert ? ("Bus status changed to " + b.status) : ("Departure time updated to " + b.depTime));
                    }
                    return ResponseEntity.ok(b);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    // PUT /api/buses/{busId}/deactivate (admin)
    @PutMapping("/{busId}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deactivate(@PathVariable String busId, Authentication auth) {
        return busService.setStatus(busId, "INACTIVE")
                .map(b -> {
                    auditService.log(auth != null ? auth.getName() : "admin", "ADMIN", "BUS_DEACTIVATED", b.busId);
                    notifyAffectedPassengers(b, "SCHEDULE_DEACTIVATED", "This bus schedule has been deactivated by Administration.");
                    return ResponseEntity.ok(b);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    // PUT /api/buses/{busId}/activate (admin)
    @PutMapping("/{busId}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> activate(@PathVariable String busId, Authentication auth) {
        return busService.setStatus(busId, "ACTIVE")
                .map(b -> {
                    auditService.log(auth != null ? auth.getName() : "admin", "ADMIN", "BUS_ACTIVATED", b.busId);
                    return ResponseEntity.ok(b);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    // DELETE /api/buses/{busId} (admin) – safe delete: deactivates if bookings exist
    @DeleteMapping("/{busId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> delete(@PathVariable String busId, Authentication auth) {
        BusService.SafeDeleteResult res = busService.safeDelete(busId);
        if (!res.found()) {
            return ResponseEntity.notFound().build();
        }
        String action = res.deactivated() ? "DEACTIVATED" : "DELETED";
        auditService.log(auth != null ? auth.getName() : "admin", "ADMIN",
                res.deactivated() ? "BUS_DEACTIVATED" : "BUS_DELETED",
                busId + " (refs=" + res.bookingCount() + ")");
        return ResponseEntity.ok(Map.of(
                "action", action,
                "deactivated", res.deactivated(),
                "deleted", res.deleted(),
                "bookingCount", res.bookingCount(),
                "message", res.message()
        ));
    }

    private void notifyAffectedPassengers(Bus bus, String noticeType, String details) {
        String today = LocalDate.now().toString();
        List<Booking> affected = bookingService.getAllBookings().stream()
                .filter(bk -> bus.busId.equalsIgnoreCase(bk.busId)
                        && "BOOKED".equalsIgnoreCase(bk.status)
                        && bk.date != null && bk.date.compareTo(today) >= 0)
                .toList();
        for (Booking bk : affected) {
            userService.findByUsername(bk.username).ifPresent(u ->
                    emailService.sendAsync(() -> emailService.sendScheduleNotice(u, bk, bus, noticeType, details)));
        }
    }

    public record CreateBusRequest(String busName, String busType, String source, String destination,
                                    String depTime, String arrTime, double fare, int totalSeats,
                                    String stops, String operationalDays) {}
    public record UpdateBusRequest(String busName, String busType, String source, String destination,
                                    String depTime, String arrTime, double fare, int totalSeats, String status,
                                    String stops, String operationalDays) {}
}
