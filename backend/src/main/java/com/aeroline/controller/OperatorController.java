package com.aeroline.controller;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.*;
import com.aeroline.service.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/operator")
@PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
public class OperatorController {

    private final UserService userService;
    private final BookingService bookingService;
    private final BusService busService;
    private final DataStore dataStore;
    private final AuditService auditService;

    public OperatorController(UserService userService, BookingService bookingService,
                              BusService busService, DataStore dataStore, AuditService auditService) {
        this.userService = userService;
        this.bookingService = bookingService;
        this.busService = busService;
        this.dataStore = dataStore;
        this.auditService = auditService;
    }

    // GET /api/operator/shift-status
    @GetMapping("/shift-status")
    public ResponseEntity<?> shiftStatus() {
        return ResponseEntity.ok(TemporalService.getPolicySnapshot());
    }

    // GET /api/operator/passengers (sanitized list of CUSTOMER accounts only)
    @GetMapping("/passengers")
    public ResponseEntity<?> listPassengers() {
        List<Map<String, Object>> passengers = userService.findAll().stream()
                .filter(u -> "CUSTOMER".equalsIgnoreCase(u.role))
                .map(u -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("username", u.username);
                    m.put("fullName", u.fullName);
                    m.put("phone", u.phone);
                    m.put("email", u.email);
                    return m;
                })
                .collect(Collectors.toList());
        return ResponseEntity.ok(passengers);
    }

    // POST /api/operator/passengers (register a CUSTOMER account)
    @PostMapping("/passengers")
    public ResponseEntity<?> registerPassenger(@RequestBody RegisterPassengerRequest req, Authentication auth) {
        String role = extractRole(auth);
        if ("OPERATOR".equals(role)) {
            TemporalService.CutoffResult opCheck = TemporalService.isRoleAuthorizedNow("OPERATOR");
            if (!opCheck.allowed()) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", opCheck.reason()));
            }
        }

        if (req.username() == null || req.username().isBlank()
                || req.password() == null || req.password().length() < 8
                || req.fullName() == null || req.fullName().isBlank()
                || req.phone() == null || req.phone().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Username, full name, phone, and a strong password (min 8 chars) are required."));
        }

        User created = userService.register(
                req.username().trim(),
                req.password(),
                req.fullName().trim(),
                req.phone().trim(),
                req.email() != null ? req.email().trim() : "");

        if (created == null) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Username already exists."));
        }

        auditService.log(auth != null ? auth.getName() : "operator", role,
                "PASSENGER_REGISTERED_BY_OPERATOR", created.username);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("username", created.username);
        resp.put("fullName", created.fullName);
        resp.put("phone", created.phone);
        resp.put("email", created.email);
        resp.put("role", created.role);
        return ResponseEntity.status(HttpStatus.CREATED).body(resp);
    }

    // GET /api/operator/tickets/verify/{pnr}
    @GetMapping("/tickets/verify/{pnr}")
    public ResponseEntity<?> verifyTicket(@PathVariable String pnr, Authentication auth) {
        String key = pnr.trim();
        Optional<Booking> bkOpt = bookingService.getBookingByPnr(key);
        if (bkOpt.isEmpty()) {
            bkOpt = bookingService.getBookingById(key);
        }
        if (bkOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "No booking or ticket found for PNR / ID: " + key));
        }

        Booking bk = bkOpt.get();
        Bus bus = busService.findById(bk.busId).orElse(null);
        CancellationRecord cancellation = dataStore.loadCancellations().stream()
                .filter(c -> c.bookingId.equalsIgnoreCase(bk.bookingId))
                .findFirst().orElse(null);

        String today = LocalDate.now().toString();
        String ticketState;
        if ("CANCELLED".equalsIgnoreCase(bk.status)) {
            ticketState = "CANCELLED";
        } else if (bk.date != null && bk.date.compareTo(today) < 0) {
            ticketState = "COMPLETED";
        } else {
            ticketState = "VALID";
        }

        auditService.log(auth != null ? auth.getName() : "operator", extractRole(auth),
                "OPERATOR_PNR_VERIFIED", "PNR=" + bk.pnr + " State=" + ticketState);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("booking", bk);
        resp.put("bus", bus);
        resp.put("cancellation", cancellation);
        resp.put("ticketState", ticketState);
        resp.put("validForTravel", "VALID".equals(ticketState));
        return ResponseEntity.ok(resp);
    }

    private String extractRole(Authentication auth) {
        if (auth == null) return "OPERATOR";
        return auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", ""))
                .findFirst().orElse("OPERATOR");
    }

    public record RegisterPassengerRequest(String username, String password, String fullName,
                                           String phone, String email) {}
}
