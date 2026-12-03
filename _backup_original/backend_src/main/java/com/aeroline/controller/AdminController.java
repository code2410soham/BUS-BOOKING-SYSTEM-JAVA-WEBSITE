package com.aeroline.controller;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.*;
import com.aeroline.service.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final UserService     userService;
    private final BookingService  bookingService;
    private final BusService      busService;
    private final DataStore       dataStore;
    private final AuditService    auditService;

    public AdminController(UserService userService, BookingService bookingService,
                            BusService busService, DataStore dataStore, AuditService auditService) {
        this.userService    = userService;
        this.bookingService = bookingService;
        this.busService     = busService;
        this.dataStore      = dataStore;
        this.auditService   = auditService;
    }

    // GET /api/admin/dashboard
    @GetMapping("/dashboard")
    public ResponseEntity<?> dashboard() {
        List<User>               users     = userService.findAll();
        List<Bus>                buses     = busService.findAll();
        List<Booking>            bookings  = bookingService.getAllBookings();
        List<Payment>            payments  = bookingService.getAllPayments();
        List<CancellationRecord> cancels   = bookingService.getAllCancellations();

        int confirmed = 0, cancelled = 0, pending = 0;
        double grossRevenue = 0;
        for (Booking bk : bookings) {
            switch (bk.status) {
                case "BOOKED"    -> { confirmed++; grossRevenue += bk.farePaid; }
                case "CANCELLED" -> cancelled++;
                default          -> pending++;
            }
        }

        double cancelPenalties = cancels.stream()
                .mapToDouble(c -> c.originalFare - c.refundAmount).sum();

        int activeBuses   = (int) buses.stream().filter(Bus::isActive).count();
        int inactiveBuses = buses.size() - activeBuses;

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalUsers",        users.size());
        summary.put("totalBuses",        buses.size());
        summary.put("activeBuses",       activeBuses);
        summary.put("inactiveBuses",     inactiveBuses);
        summary.put("totalBookings",     bookings.size());
        summary.put("confirmedBookings", confirmed);
        summary.put("cancelledBookings", cancelled);
        summary.put("pendingBookings",   pending);
        summary.put("grossRevenue",      grossRevenue);
        summary.put("cancelPenalties",   cancelPenalties);
        summary.put("netRevenue",        grossRevenue + cancelPenalties);
        summary.put("totalPayments",     payments.size());
        return ResponseEntity.ok(summary);
    }

    // GET /api/admin/users
    @GetMapping("/users")
    public ResponseEntity<?> listUsers() {
        return ResponseEntity.ok(userService.findAll().stream()
                .map(this::sanitizeUser)
                .collect(Collectors.toList()));
    }

    // POST /api/admin/users
    @PostMapping("/users")
    public ResponseEntity<?> createUser(@RequestBody CreateUserRequest req) {
        User user = userService.adminCreateUser(req.username(), req.password(),
                req.fullName(), req.phone(), req.email(), req.role());
        return user != null
                ? ResponseEntity.status(HttpStatus.CREATED).body(sanitizeUser(user))
                : ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("error", "Username already exists."));
    }

    // PUT /api/admin/users/{username}/unlock
    @PutMapping("/users/{username}/unlock")
    public ResponseEntity<?> unlockUser(@PathVariable String username) {
        return userService.adminUnlockUser(username)
                ? ResponseEntity.ok(Map.of("message", "User unlocked."))
                : ResponseEntity.notFound().build();
    }

    // PUT /api/admin/users/{username}/reset-password
    @PutMapping("/users/{username}/reset-password")
    public ResponseEntity<?> resetPassword(@PathVariable String username,
                                            @RequestBody ResetPasswordRequest req) {
        return userService.adminResetPassword(username, req.newPassword())
                ? ResponseEntity.ok(Map.of("message", "Password reset."))
                : ResponseEntity.notFound().build();
    }

    // GET /api/admin/reports/revenue
    @GetMapping("/reports/revenue")
    public ResponseEntity<?> revenueReport() {
        List<Booking> bookings = bookingService.getAllBookings();
        List<CancellationRecord> cancels = bookingService.getAllCancellations();

        // Revenue by bus
        Map<String, Double> byBus = new LinkedHashMap<>();
        for (Booking bk : bookings) {
            if ("BOOKED".equals(bk.status)) {
                byBus.merge(bk.busId, bk.farePaid, Double::sum);
            }
        }

        return ResponseEntity.ok(Map.of(
                "revenueByBus",     byBus,
                "totalGross",       byBus.values().stream().mapToDouble(d -> d).sum(),
                "totalCancels",     cancels.size(),
                "totalRefunds",     cancels.stream().mapToDouble(c -> c.refundAmount).sum()
        ));
    }

    // GET /api/admin/bookings/all
    @GetMapping("/bookings")
    public ResponseEntity<?> allBookings() {
        return ResponseEntity.ok(bookingService.getAllBookings());
    }

    // GET /api/admin/payments
    @GetMapping("/payments")
    public ResponseEntity<?> allPayments() {
        return ResponseEntity.ok(bookingService.getAllPayments());
    }

    // GET /api/admin/cancellations
    @GetMapping("/cancellations")
    public ResponseEntity<?> allCancellations() {
        return ResponseEntity.ok(bookingService.getAllCancellations());
    }

    // GET /api/route-requests (also accessible by OPERATOR via SecurityConfig)
    @GetMapping("/route-requests")
    public ResponseEntity<?> routeRequests() {
        return ResponseEntity.ok(dataStore.loadRouteRequests());
    }

    // PUT /api/admin/route-requests/{requestId}
    @PutMapping("/route-requests/{requestId}")
    public ResponseEntity<?> replyRouteRequest(@PathVariable String requestId,
                                                @RequestBody RouteRequestReply req) {
        List<RouteRequest> requests = dataStore.loadRouteRequests();
        for (RouteRequest rr : requests) {
            if (rr.requestId.equalsIgnoreCase(requestId)) {
                rr.status     = req.status() != null ? req.status() : rr.status;
                rr.adminReply = req.adminReply() != null ? req.adminReply() : rr.adminReply;
                dataStore.saveRouteRequests(requests);
                return ResponseEntity.ok(rr);
            }
        }
        return ResponseEntity.notFound().build();
    }

    private Map<String, Object> sanitizeUser(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("username",       u.username);
        m.put("fullName",       u.fullName);
        m.put("phone",          u.phone);
        m.put("email",          u.email);
        m.put("role",           u.role);
        m.put("failedAttempts", u.failedAttempts);
        m.put("locked",         u.lockoutUntil > System.currentTimeMillis());
        m.put("createdAt",      u.createdAt);
        m.put("lastLogin",      u.lastLogin);
        return m;
    }

    // GET /api/admin/audit-logs
    @GetMapping("/audit-logs")
    public ResponseEntity<?> auditLogs(@RequestParam(defaultValue = "200") int limit) {
        return ResponseEntity.ok(auditService.getRecentLogs(limit));
    }

    // GET /api/admin/temporal
    @GetMapping("/temporal")
    public ResponseEntity<?> getTemporalConfig() {
        return ResponseEntity.ok(TemporalService.getPolicySnapshot());
    }

    // PUT /api/admin/temporal
    @PutMapping("/temporal")
    public ResponseEntity<?> updateTemporalConfig(@RequestBody TemporalUpdateRequest req) {
        TemporalService.updatePolicy(
                req.operatorStartHour(), req.operatorStartMinute(),
                req.operatorEndHour(), req.operatorEndMinute(),
                req.operatorAllowedDays(), req.maxAdvanceBookingDays(),
                req.bookingCutoffMinutes(), req.cancellationCutoffHours(),
                req.rescheduleCutoffHours(), req.emergencyOverride24x7());
        auditService.log("admin", "ADMIN", "TEMPORAL_POLICY_UPDATED", "TRBAC settings updated");
        return ResponseEntity.ok(TemporalService.getPolicySnapshot());
    }

    // GET /api/admin/bookings/export (CSV)
    @GetMapping(value = "/bookings/export", produces = "text/csv")
    public ResponseEntity<String> exportBookingsCsv() {
        StringBuilder sb = new StringBuilder("BookingID,PNR,Username,BusID,Date,Seats,FarePaid,PaymentStatus,Status,Timestamp\n");
        for (Booking bk : bookingService.getAllBookings()) {
            sb.append(csv(bk.bookingId)).append(",")
              .append(csv(bk.pnr)).append(",")
              .append(csv(bk.username)).append(",")
              .append(csv(bk.busId)).append(",")
              .append(csv(bk.date)).append(",")
              .append(csv(bk.seatNumbers.toString())).append(",")
              .append(String.format("%.2f", bk.farePaid)).append(",")
              .append(csv(bk.paymentStatus)).append(",")
              .append(csv(bk.status)).append(",")
              .append(csv(bk.timestamp)).append("\n");
        }
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"aeroline_bookings.csv\"")
                .body(sb.toString());
    }

    // PUT /api/admin/payments/{paymentRef}/confirm (for CASH/PENDING)
    @PutMapping("/payments/{paymentRef}/confirm")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ResponseEntity<?> confirmPayment(@PathVariable String paymentRef) {
        List<Payment> payments = dataStore.loadPayments();
        for (Payment p : payments) {
            if (p.paymentRef.equalsIgnoreCase(paymentRef)) {
                p.status = "SUCCESSFUL";
                dataStore.savePayments(payments);
                List<Booking> bookings = dataStore.loadBookings();
                for (Booking bk : bookings) {
                    if (bk.bookingId.equalsIgnoreCase(p.bookingId)) {
                        bk.paymentStatus = "SUCCESSFUL";
                        break;
                    }
                }
                dataStore.saveBookings(bookings);
                auditService.log("staff", "STAFF", "PAYMENT_CONFIRMED", paymentRef);
                return ResponseEntity.ok(p);
            }
        }
        return ResponseEntity.notFound().build();
    }

    private String csv(String s) {
        if (s == null) return "\"\"";
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    public record CreateUserRequest(String username, String password, String fullName,
                                     String phone, String email, String role) {}
    public record ResetPasswordRequest(String newPassword) {}
    public record RouteRequestReply(String status, String adminReply) {}
    public record TemporalUpdateRequest(
            Integer operatorStartHour, Integer operatorStartMinute,
            Integer operatorEndHour, Integer operatorEndMinute,
            List<String> operatorAllowedDays, Integer maxAdvanceBookingDays,
            Integer bookingCutoffMinutes, Integer cancellationCutoffHours,
            Integer rescheduleCutoffHours, Boolean emergencyOverride24x7) {}
}
