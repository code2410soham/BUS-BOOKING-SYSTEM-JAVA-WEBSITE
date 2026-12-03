package com.aeroline.controller;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.*;
import com.aeroline.service.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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
    private final EmailService    emailService;
    private final FlatFileImporterService importerService;

    public AdminController(UserService userService, BookingService bookingService,
                            BusService busService, DataStore dataStore,
                            AuditService auditService, EmailService emailService,
                            FlatFileImporterService importerService) {
        this.userService     = userService;
        this.bookingService  = bookingService;
        this.busService      = busService;
        this.dataStore       = dataStore;
        this.auditService    = auditService;
        this.emailService    = emailService;
        this.importerService = importerService;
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
    public ResponseEntity<?> createUser(@RequestBody CreateUserRequest req, Authentication auth) {
        User user = userService.adminCreateUser(req.username(), req.password(),
                req.fullName(), req.phone(), req.email(), req.role());
        if (user == null) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Username already exists."));
        }
        auditService.log(actor(auth), "ADMIN", "USER_CREATED", user.username + " role=" + user.role);
        return ResponseEntity.status(HttpStatus.CREATED).body(sanitizeUser(user));
    }

    // PUT /api/admin/users/{username}/unlock
    @PutMapping("/users/{username}/unlock")
    public ResponseEntity<?> unlockUser(@PathVariable String username, Authentication auth) {
        if (!userService.adminUnlockUser(username)) return ResponseEntity.notFound().build();
        auditService.log(actor(auth), "ADMIN", "USER_UNLOCKED", username);
        return ResponseEntity.ok(Map.of("message", "User unlocked."));
    }

    // PUT /api/admin/users/{username}/lock
    @PutMapping("/users/{username}/lock")
    public ResponseEntity<?> lockUser(@PathVariable String username, Authentication auth) {
        if (auth != null && auth.getName().equalsIgnoreCase(username)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Cannot lock your own admin account."));
        }
        if (!userService.adminLockUser(username)) return ResponseEntity.notFound().build();
        auditService.log(actor(auth), "ADMIN", "USER_LOCKED", username);
        return ResponseEntity.ok(Map.of("message", "User locked."));
    }

    // PUT /api/admin/users/{username}/role
    @PutMapping("/users/{username}/role")
    public ResponseEntity<?> updateUserRole(@PathVariable String username,
                                            @RequestBody UpdateRoleRequest req,
                                            Authentication auth) {
        if (auth != null && auth.getName().equalsIgnoreCase(username)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Cannot change your own role."));
        }
        if (req.role() == null || (!req.role().equalsIgnoreCase("ADMIN")
                && !req.role().equalsIgnoreCase("OPERATOR")
                && !req.role().equalsIgnoreCase("CUSTOMER"))) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid role. Must be ADMIN, OPERATOR, or CUSTOMER."));
        }
        if (!userService.adminUpdateRole(username, req.role())) return ResponseEntity.notFound().build();
        auditService.log(actor(auth), "ADMIN", "USER_ROLE_UPDATED", username + " -> " + req.role().toUpperCase());
        return ResponseEntity.ok(Map.of("message", "User role updated to " + req.role().toUpperCase()));
    }

    // PUT /api/admin/users/{username}/reset-password
    @PutMapping("/users/{username}/reset-password")
    public ResponseEntity<?> resetPassword(@PathVariable String username,
                                            @RequestBody ResetPasswordRequest req,
                                            Authentication auth) {
        if (!userService.adminResetPassword(username, req.newPassword())) return ResponseEntity.notFound().build();
        auditService.log(actor(auth), "ADMIN", "USER_PASSWORD_RESET", username);
        return ResponseEntity.ok(Map.of("message", "Password reset."));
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

    // GET /api/admin/reports/bus-utility
    @GetMapping("/reports/bus-utility")
    public ResponseEntity<?> busUtilityReport() {
        List<Bus> buses = busService.findAll();
        List<Booking> bookings = bookingService.getAllBookings();

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Bus bus : buses) {
            int totalBookings = 0;
            int confirmedBookings = 0;
            int cancelledBookings = 0;
            int seatsBooked = 0;
            double grossRevenue = 0.0;
            Set<String> activeDates = new HashSet<>();

            for (Booking bk : bookings) {
                if (!bus.busId.equalsIgnoreCase(bk.busId)) continue;
                totalBookings++;
                if ("BOOKED".equals(bk.status)) {
                    confirmedBookings++;
                    seatsBooked += bk.seatNumbers != null ? bk.seatNumbers.size() : 0;
                    grossRevenue += bk.farePaid;
                    if (bk.date != null && !bk.date.isBlank()) activeDates.add(bk.date);
                } else if ("CANCELLED".equals(bk.status)) {
                    cancelledBookings++;
                }
            }

            int tripsCount = Math.max(1, activeDates.size());
            int capacityAcrossTrips = bus.totalSeats * tripsCount;
            double utilizationPct = capacityAcrossTrips > 0
                    ? Math.round((seatsBooked * 10000.0) / capacityAcrossTrips) / 100.0
                    : 0.0;

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("busId", bus.busId);
            row.put("busName", bus.busName);
            row.put("busType", bus.busType);
            row.put("route", bus.source + " -> " + bus.destination);
            row.put("status", bus.status);
            row.put("totalSeats", bus.totalSeats);
            row.put("totalBookings", totalBookings);
            row.put("confirmedBookings", confirmedBookings);
            row.put("cancelledBookings", cancelledBookings);
            row.put("seatsBooked", seatsBooked);
            row.put("activeDates", activeDates.size());
            row.put("utilizationPct", utilizationPct);
            row.put("grossRevenue", Math.round(grossRevenue * 100.0) / 100.0);
            rows.add(row);
        }
        return ResponseEntity.ok(rows);
    }

    // GET /api/admin/reports/monthly
    @GetMapping("/reports/monthly")
    public ResponseEntity<?> monthlyRevenueReport() {
        List<Booking> bookings = bookingService.getAllBookings();
        List<CancellationRecord> cancels = bookingService.getAllCancellations();

        Map<String, double[]> byMonth = new TreeMap<>(Comparator.reverseOrder());
        // [0]=confirmedCount, [1]=cancelledCount, [2]=grossRevenue, [3]=refunds, [4]=penalties
        for (Booking bk : bookings) {
            String month = extractMonth(bk.date, bk.timestamp);
            double[] acc = byMonth.computeIfAbsent(month, k -> new double[5]);
            if ("BOOKED".equals(bk.status)) {
                acc[0] += 1;
                acc[2] += bk.farePaid;
            } else if ("CANCELLED".equals(bk.status)) {
                acc[1] += 1;
            }
        }
        for (CancellationRecord cr : cancels) {
            String month = extractMonth(null, cr.timestamp);
            double[] acc = byMonth.computeIfAbsent(month, k -> new double[5]);
            acc[3] += cr.refundAmount;
            acc[4] += Math.max(0, cr.originalFare - cr.refundAmount);
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (var entry : byMonth.entrySet()) {
            double[] acc = entry.getValue();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("month", entry.getKey());
            m.put("confirmedBookings", (int) acc[0]);
            m.put("cancelledBookings", (int) acc[1]);
            m.put("grossRevenue", Math.round(acc[2] * 100.0) / 100.0);
            m.put("refundsIssued", Math.round(acc[3] * 100.0) / 100.0);
            m.put("penaltiesRetained", Math.round(acc[4] * 100.0) / 100.0);
            m.put("netRevenue", Math.round((acc[2] + acc[4]) * 100.0) / 100.0);
            result.add(m);
        }
        return ResponseEntity.ok(result);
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

    // PUT /api/admin/cancellations/{cancelRef}/process-refund
    @PutMapping("/cancellations/{cancelRef}/process-refund")
    public ResponseEntity<?> processRefund(@PathVariable String cancelRef,
                                           @RequestBody ProcessRefundRequest req,
                                           Authentication auth) {
        List<CancellationRecord> cancels = dataStore.loadCancellations();
        CancellationRecord target = null;
        for (CancellationRecord cr : cancels) {
            if (cr.cancelRef.equalsIgnoreCase(cancelRef)) {
                target = cr;
                break;
            }
        }
        if (target == null) {
            return ResponseEntity.notFound().build();
        }

        if (req.refundAmount() != null) {
            if (req.refundAmount() < 0 || req.refundAmount() > target.originalFare) {
                return ResponseEntity.badRequest().body(Map.of(
                        "error", "Refund amount must be between 0 and original fare (" + target.originalFare + ")."));
            }
            target.refundAmount = Math.round(req.refundAmount() * 100.0) / 100.0;
        }
        String newStatus = (req.status() != null && !req.status().isBlank())
                ? req.status().trim().toUpperCase()
                : "PROCESSED";
        target.refundStatus = newStatus;

        String txRef = (req.transactionRef() != null && !req.transactionRef().isBlank())
                ? req.transactionRef().trim()
                : "RFD-" + System.currentTimeMillis();
        String noteSuffix = " [Ref: " + txRef
                + (req.notes() != null && !req.notes().isBlank() ? " | " + req.notes().trim() : "")
                + " | By " + actor(auth) + " at " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) + "]";
        if (target.reason == null || !target.reason.contains("[Ref: " + txRef)) {
            target.reason = (target.reason != null ? target.reason : "") + noteSuffix;
        }
        dataStore.saveCancellations(cancels);

        if ("PROCESSED".equals(newStatus) || "COMPLETED".equals(newStatus) || "REFUNDED".equals(newStatus)) {
            List<Booking> bookings = dataStore.loadBookings();
            for (Booking bk : bookings) {
                if (bk.bookingId.equalsIgnoreCase(target.bookingId)) {
                    bk.paymentStatus = "REFUNDED";
                    break;
                }
            }
            dataStore.saveBookings(bookings);

            List<Payment> payments = dataStore.loadPayments();
            for (Payment p : payments) {
                if (p.bookingId.equalsIgnoreCase(target.bookingId)) {
                    p.status = "REFUNDED";
                    p.notes = "Refund " + newStatus + ": Rs. " + String.format("%.2f", target.refundAmount)
                            + " (TXN: " + txRef + ")";
                    break;
                }
            }
            dataStore.savePayments(payments);
        }

        auditService.log(actor(auth), "ADMIN", "REFUND_PROCESSED",
                cancelRef + " Booking=" + target.bookingId + " Amount=" + target.refundAmount + " TXN=" + txRef + " Status=" + newStatus);
        final CancellationRecord finalTarget = target;
        userService.findByUsername(target.username)
                .ifPresent(u -> emailService.sendAsync(() -> emailService.sendRefundStatusUpdate(u, finalTarget)));
        return ResponseEntity.ok(target);
    }

    // GET /api/admin/tickets/verify/{pnr}
    @GetMapping("/tickets/verify/{pnr}")
    public ResponseEntity<?> verifyTicketByPnr(@PathVariable String pnr, Authentication auth) {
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
        User user = userService.findByUsername(bk.username).orElse(null);
        Payment payment = dataStore.loadPayments().stream()
                .filter(p -> p.bookingId.equalsIgnoreCase(bk.bookingId))
                .findFirst().orElse(null);
        CancellationRecord cancellation = dataStore.loadCancellations().stream()
                .filter(c -> c.bookingId.equalsIgnoreCase(bk.bookingId))
                .findFirst().orElse(null);

        auditService.log(actor(auth), "ADMIN", "PNR_VERIFIED", "PNR=" + bk.pnr + " Booking=" + bk.bookingId);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("booking", bk);
        resp.put("bus", bus);
        resp.put("user", user != null ? sanitizeUser(user) : null);
        resp.put("payment", payment);
        resp.put("cancellation", cancellation);
        resp.put("validForTravel", "BOOKED".equals(bk.status));
        return ResponseEntity.ok(resp);
    }

    // POST /api/admin/bookings/purge
    @PostMapping("/bookings/purge")
    public ResponseEntity<?> purgeBookingHistory(@RequestBody PurgeHistoryRequest req, Authentication auth) {
        if (req.confirmPhrase() == null || !req.confirmPhrase().trim().equals("PURGE BOOKING HISTORY")) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Confirmation phrase mismatch. Type exactly: PURGE BOOKING HISTORY"));
        }
        String scope = req.scope() != null ? req.scope().trim().toUpperCase() : "";
        if (!scope.equals("CANCELLED_ONLY") && !scope.equals("COMPLETED_PAST") && !scope.equals("ALL_BOOKINGS")) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Invalid scope. Must be CANCELLED_ONLY, COMPLETED_PAST, or ALL_BOOKINGS."));
        }

        // Create timestamped backup before destructive operation
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        File backupDir = new File(new File(dataStore.getDataDir(), "backups"), "purge_" + ts);
        backupDir.mkdirs();
        String[] filesToBackup = {"bookings.txt", "payments.txt", "cancellations.txt", "whatsapp_deliveries.txt"};
        for (String name : filesToBackup) {
            File src = new File(dataStore.getDataDir(), name);
            if (src.exists()) {
                try {
                    Files.copy(src.toPath(), new File(backupDir, name).toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (Exception e) {
                    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                            .body(Map.of("error", "Backup failed before purge: " + e.getMessage()));
                }
            }
        }

        String today = LocalDate.now().toString();
        List<Booking> allBookings = dataStore.loadBookings();
        Set<String> purgedBookingIds = new HashSet<>();
        List<Booking> remainingBookings = new ArrayList<>();

        for (Booking bk : allBookings) {
            boolean shouldPurge = switch (scope) {
                case "ALL_BOOKINGS" -> true;
                case "CANCELLED_ONLY" -> "CANCELLED".equalsIgnoreCase(bk.status);
                case "COMPLETED_PAST" -> bk.date != null && bk.date.compareTo(today) < 0;
                default -> false;
            };
            if (shouldPurge) {
                purgedBookingIds.add(bk.bookingId);
            } else {
                remainingBookings.add(bk);
            }
        }

        List<Payment> allPayments = dataStore.loadPayments();
        List<Payment> remainingPayments = allPayments.stream()
                .filter(p -> !purgedBookingIds.contains(p.bookingId))
                .collect(Collectors.toList());

        List<CancellationRecord> allCancels = dataStore.loadCancellations();
        List<CancellationRecord> remainingCancels = allCancels.stream()
                .filter(c -> !purgedBookingIds.contains(c.bookingId))
                .collect(Collectors.toList());

        List<WhatsAppDelivery> allDeliveries = dataStore.loadDeliveries();
        List<WhatsAppDelivery> remainingDeliveries = allDeliveries.stream()
                .filter(d -> !purgedBookingIds.contains(d.bookingId))
                .collect(Collectors.toList());

        dataStore.saveBookings(remainingBookings);
        dataStore.savePayments(remainingPayments);
        dataStore.saveCancellations(remainingCancels);
        dataStore.saveDeliveries(remainingDeliveries);

        int purgedBookingsCount = purgedBookingIds.size();
        int purgedPaymentsCount = allPayments.size() - remainingPayments.size();
        int purgedCancelsCount = allCancels.size() - remainingCancels.size();

        String reason = (req.reason() != null && !req.reason().isBlank()) ? req.reason().trim() : "Admin maintenance purge";
        auditService.log(actor(auth), "ADMIN", "BOOKING_HISTORY_PURGED",
                "Scope=" + scope + " Bookings=" + purgedBookingsCount
                        + " Payments=" + purgedPaymentsCount + " Cancels=" + purgedCancelsCount
                        + " Backup=" + backupDir.getAbsolutePath() + " Reason=" + reason);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("scope", scope);
        result.put("purgedBookings", purgedBookingsCount);
        result.put("purgedPayments", purgedPaymentsCount);
        result.put("purgedCancellations", purgedCancelsCount);
        result.put("remainingBookings", remainingBookings.size());
        result.put("backupPath", backupDir.getAbsolutePath());
        result.put("message", "Purged " + purgedBookingsCount + " booking(s) safely. Backup saved.");
        return ResponseEntity.ok(result);
    }

    // GET /api/route-requests (also accessible by OPERATOR via SecurityConfig)
    @GetMapping("/route-requests")
    public ResponseEntity<?> routeRequests() {
        return ResponseEntity.ok(dataStore.loadRouteRequests());
    }

    // PUT /api/admin/route-requests/{requestId}
    @PutMapping("/route-requests/{requestId}")
    public ResponseEntity<?> replyRouteRequest(@PathVariable String requestId,
                                                @RequestBody RouteRequestReply req,
                                                Authentication auth) {
        List<RouteRequest> requests = dataStore.loadRouteRequests();
        for (RouteRequest rr : requests) {
            if (rr.requestId.equalsIgnoreCase(requestId)) {
                rr.status     = req.status() != null ? req.status() : rr.status;
                rr.adminReply = req.adminReply() != null ? req.adminReply() : rr.adminReply;
                dataStore.saveRouteRequests(requests);
                auditService.log(actor(auth), "ADMIN", "ROUTE_REQUEST_" + rr.status,
                        requestId + " (" + rr.source + " -> " + rr.destination + ")");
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
    public ResponseEntity<String> exportBookingsCsv(Authentication auth) {
        StringBuilder sb = new StringBuilder("BookingID,PNR,Username,BusID,Date,Seats,FarePaid,PaymentStatus,Status,Timestamp\n");
        List<Booking> all = bookingService.getAllBookings();
        for (Booking bk : all) {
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
        auditService.log(actor(auth), "ADMIN", "BOOKINGS_CSV_EXPORTED", "Exported " + all.size() + " booking(s)");
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"aeroline_bookings.csv\"")
                .body(sb.toString());
    }

    // POST /api/admin/system/import-flat-files?dryRun=true
    @PostMapping("/system/import-flat-files")
    public ResponseEntity<?> importFlatFiles(@RequestParam(defaultValue = "true") boolean dryRun,
                                             Authentication auth) {
        FlatFileImporterService.MigrationReport report = importerService.importAll(dryRun);
        auditService.log(actor(auth), "ADMIN", "FLAT_FILE_IMPORT",
                "dryRun=" + dryRun + " valid=" + report.valid() + " tickets=" + report.ticketsMigrated());
        return ResponseEntity.ok(report);
    }

    // GET /api/admin/emails/status
    @GetMapping("/emails/status")
    public ResponseEntity<?> emailConfigStatus() {
        return ResponseEntity.ok(emailService.getConfigStatus());
    }

    // GET /api/admin/emails/deliveries
    @GetMapping("/emails/deliveries")
    public ResponseEntity<?> emailDeliveries() {
        return ResponseEntity.ok(emailService.getRecentDeliveries());
    }

    // POST /api/admin/emails/test
    @PostMapping("/emails/test")
    public ResponseEntity<?> sendTestEmail(@RequestBody Map<String, String> req, Authentication auth) {
        String to = req != null ? req.get("to") : null;
        if (to == null || to.isBlank()) {
            to = userService.findByUsername(actor(auth)).map(u -> u.email).orElse("");
        }
        if (to == null || to.isBlank() || !to.contains("@")) {
            return ResponseEntity.badRequest().body(Map.of("error", "Valid recipient email address is required."));
        }
        boolean sent = emailService.sendTestEmail(to.trim());
        return sent
                ? ResponseEntity.ok(Map.of("message", "Test email sent to " + to.trim()))
                : ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                        .body(Map.of("error", "SMTP delivery failed or SMTP is not configured. Check Email Delivery Log."));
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
                Booking matchedBk = bookings.stream()
                        .filter(bk -> bk.bookingId.equalsIgnoreCase(p.bookingId))
                        .findFirst().orElse(null);
                if (matchedBk != null) {
                    userService.findByUsername(matchedBk.username)
                            .ifPresent(u -> emailService.sendAsync(() -> emailService.sendPaymentNotification(u, matchedBk, p)));
                }
                return ResponseEntity.ok(p);
            }
        }
        return ResponseEntity.notFound().build();
    }

    private String csv(String s) {
        if (s == null) return "\"\"";
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private String actor(Authentication auth) {
        return auth != null ? auth.getName() : "admin";
    }

    private String extractMonth(String date, String timestamp) {
        if (date != null && date.length() >= 7) return date.substring(0, 7);
        if (timestamp != null && timestamp.length() >= 7) return timestamp.substring(0, 7);
        return "UNKNOWN";
    }

    public record CreateUserRequest(String username, String password, String fullName,
                                     String phone, String email, String role) {}
    public record UpdateRoleRequest(String role) {}
    public record ResetPasswordRequest(String newPassword) {}
    public record RouteRequestReply(String status, String adminReply) {}
    public record ProcessRefundRequest(Double refundAmount, String transactionRef, String status, String notes) {}
    public record PurgeHistoryRequest(String scope, String confirmPhrase, String reason) {}
    public record TemporalUpdateRequest(
            Integer operatorStartHour, Integer operatorStartMinute,
            Integer operatorEndHour, Integer operatorEndMinute,
            List<String> operatorAllowedDays, Integer maxAdvanceBookingDays,
            Integer bookingCutoffMinutes, Integer cancellationCutoffHours,
            Integer rescheduleCutoffHours, Boolean emergencyOverride24x7) {}
}
