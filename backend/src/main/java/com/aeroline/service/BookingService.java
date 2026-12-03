package com.aeroline.service;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.*;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * BookingService – thread-safe seat reservation, 5% GST fare calculation,
 * cryptographically random 10-character PNRs, tiered cancellation refunds,
 * booking rescheduling, and passenger loyalty statistics.
 */
@Service
public class BookingService {

    private final DataStore dataStore;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String PNR_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    public BookingService(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    public record BookingOutcome(boolean success, Booking booking, String error) {}
    public record RescheduleOutcome(boolean success, Booking booking, String error) {}
    public record RefundPreview(boolean allowed, double originalFare, double refundAmount, int refundPercent, String reason) {}

    // ── Seat Queries ───────────────────────────────────────────────────

    public synchronized Set<Integer> getOccupiedSeats(String busId, String date) {
        Set<Integer> occupied = new HashSet<>();
        for (Booking bk : dataStore.loadBookings()) {
            if (bk.busId.equals(busId) && bk.date.equals(date)
                    && "BOOKED".equals(bk.status)) {
                occupied.addAll(bk.seatNumbers);
            }
        }
        return occupied;
    }

    // ── Booking Creation ───────────────────────────────────────────────

    public synchronized Booking createBooking(String username, String busId, String date,
                                               List<Integer> seatNumbers, List<Passenger> passengers,
                                               String paymentMethod) {
        BookingOutcome outcome = createBookingWithOutcome(username, busId, date, seatNumbers, passengers, paymentMethod);
        return outcome.success() ? outcome.booking() : null;
    }

    public synchronized BookingOutcome createBookingWithOutcome(String username, String busId, String date,
                                                                 List<Integer> seatNumbers, List<Passenger> passengers,
                                                                 String paymentMethod) {
        if (seatNumbers == null || seatNumbers.isEmpty()) {
            return new BookingOutcome(false, null, "Please select at least one seat.");
        }

        // Look up bus
        Bus bus = dataStore.loadBuses().stream()
                .filter(b -> b.busId.equalsIgnoreCase(busId))
                .findFirst().orElse(null);
        if (bus == null) {
            return new BookingOutcome(false, null, "Bus not found.");
        }
        if (!bus.isActive()) {
            return new BookingOutcome(false, null, "This bus is not currently active (" + bus.status + ").");
        }

        // Enforce temporal advance booking (60 days) & 30-min departure cutoff
        TemporalService.CutoffResult cutoff = TemporalService.isBookingAllowed(date, bus.depTime);
        if (!cutoff.allowed()) {
            return new BookingOutcome(false, null, cutoff.reason());
        }

        List<Booking> bookings = dataStore.loadBookings();

        // Check seat availability & bounds
        Set<Integer> occupied = new HashSet<>();
        for (Booking bk : bookings) {
            if (bk.busId.equals(busId) && bk.date.equals(date) && "BOOKED".equals(bk.status)) {
                occupied.addAll(bk.seatNumbers);
            }
        }
        for (int seat : seatNumbers) {
            if (seat < 1 || seat > bus.totalSeats) {
                return new BookingOutcome(false, null, "Invalid seat number: " + seat);
            }
            if (occupied.contains(seat)) {
                return new BookingOutcome(false, null, "Seat " + seat + " is no longer available. Please re-select.");
            }
        }

        // Calculate fare with 5% GST
        double baseFare = bus.fare * seatNumbers.size();
        double tax      = baseFare * 0.05;
        double total    = baseFare + tax;

        String method = paymentMethod != null ? paymentMethod.trim().toUpperCase() : "CASH";
        // Station CASH starts as PENDING until operator/admin confirms; online methods carry payment ref
        String payStatus = "CASH".equals(method) ? "PENDING" : "SUCCESSFUL";

        String bookingId = generateBookingId(bookings);
        String pnr       = generateUniquePNR(bookings);
        String payRef    = "PAY-" + (10000 + SECURE_RANDOM.nextInt(90000));
        String timestamp = now();

        Booking bk = new Booking(bookingId, pnr, username, busId, date,
                seatNumbers, passengers, total,
                payStatus, payRef, "BOOKED", timestamp);

        bookings.add(bk);
        dataStore.saveBookings(bookings);

        // Record payment
        List<Payment> payments = dataStore.loadPayments();
        payments.add(new Payment(payRef, bookingId, username, total,
                method, payStatus, timestamp, "Web booking (" + method + ")"));
        dataStore.savePayments(payments);

        return new BookingOutcome(true, bk, "");
    }

    // ── Cancellation & Tiered Refunds ──────────────────────────────────

    public RefundPreview previewCancellation(String bookingId, String requestingUser, String role) {
        Booking target = getBookingById(bookingId).orElse(null);
        if (target == null) return new RefundPreview(false, 0, 0, 0, "Booking not found.");
        if (!"ADMIN".equals(role) && !"OPERATOR".equals(role) && !target.username.equalsIgnoreCase(requestingUser)) {
            return new RefundPreview(false, 0, 0, 0, "Access denied.");
        }
        if (!"BOOKED".equals(target.status)) {
            return new RefundPreview(false, target.farePaid, 0, 0, "Booking is already " + target.status + ".");
        }

        Bus bus = dataStore.loadBuses().stream()
                .filter(b -> b.busId.equalsIgnoreCase(target.busId))
                .findFirst().orElse(null);

        String depTime = bus != null ? bus.depTime : "";
        TemporalService.CutoffResult cutoff = TemporalService.isCancellationAllowed(target.date, depTime);
        if (!cutoff.allowed() && !"ADMIN".equals(role)) {
            return new RefundPreview(false, target.farePaid, 0, 0, cutoff.reason());
        }

        double hoursLeft = TemporalService.getHoursUntilDeparture(target.date, depTime);
        int pct = computeTieredRefundPercent(hoursLeft, "ADMIN".equals(role));
        double refund = Math.round(target.farePaid * (pct / 100.0) * 100.0) / 100.0;
        return new RefundPreview(true, target.farePaid, refund, pct, "");
    }

    public synchronized CancellationRecord cancelBooking(String bookingId, String requestingUser,
                                                          String role, String reason) {
        List<Booking> bookings = dataStore.loadBookings();
        Booking target = null;
        for (Booking bk : bookings) {
            if (bk.bookingId.equalsIgnoreCase(bookingId)) { target = bk; break; }
        }

        if (target == null) return null;
        if (!"ADMIN".equals(role) && !"OPERATOR".equals(role) && !target.username.equalsIgnoreCase(requestingUser)) {
            return null;
        }
        if (!"BOOKED".equals(target.status)) return null;

        final String targetBusId = target.busId;
        Bus bus = dataStore.loadBuses().stream()
                .filter(b -> b.busId.equalsIgnoreCase(targetBusId))
                .findFirst().orElse(null);

        String depTime = bus != null ? bus.depTime : "";
        TemporalService.CutoffResult cutoff = TemporalService.isCancellationAllowed(target.date, depTime);
        if (!cutoff.allowed() && !"ADMIN".equals(role)) {
            return null; // Within 2-hour cutoff -> 0% refund & prohibited
        }

        double hoursLeft = TemporalService.getHoursUntilDeparture(target.date, depTime);
        int pct = computeTieredRefundPercent(hoursLeft, "ADMIN".equals(role));
        double refund = Math.round(target.farePaid * (pct / 100.0) * 100.0) / 100.0;

        String cancelRef = "CXL-" + (10000 + SECURE_RANDOM.nextInt(90000));
        String timestamp = now();

        // Update booking status (seats are released atomically since occupied only counts BOOKED)
        // Operator cancellations queue refund as PENDING so Admin processes actual payout
        boolean isOperator = "OPERATOR".equalsIgnoreCase(role);
        target.status        = "CANCELLED";
        target.paymentStatus = isOperator ? "REFUND_PENDING" : "REFUNDED";
        dataStore.saveBookings(bookings);

        // Record cancellation
        List<CancellationRecord> cancels = dataStore.loadCancellations();
        CancellationRecord cr = new CancellationRecord(cancelRef, bookingId,
                target.username, target.farePaid, refund,
                isOperator ? "PENDING" : "PROCESSED", timestamp,
                (reason != null && !reason.isBlank() ? reason : "Customer request") + " (" + pct + "% refund)");
        cancels.add(cr);
        dataStore.saveCancellations(cancels);

        // Update payment record
        List<Payment> payments = dataStore.loadPayments();
        for (Payment p : payments) {
            if (p.bookingId.equalsIgnoreCase(bookingId)) {
                p.status = isOperator ? "REFUND_PENDING" : "REFUNDED";
                p.notes  = (isOperator ? "Refund Pending (" : "Refund (") + pct + "%): Rs. " + String.format("%.2f", refund);
                break;
            }
        }
        dataStore.savePayments(payments);

        return cr;
    }

    /**
     * Tiered refund policy:
     *  > 24h before departure: 90%
     *  12h - 24h: 75%
     *  2h - 12h: 50%
     *  < 2h: 0% (prohibited unless admin override)
     */
    public static int computeTieredRefundPercent(double hoursUntilDep, boolean adminOverride) {
        if (hoursUntilDep > 24.0) return 90;
        if (hoursUntilDep >= 12.0) return 75;
        if (hoursUntilDep >= 2.0) return 50;
        return adminOverride ? 50 : 0;
    }

    // ── Rescheduling ───────────────────────────────────────────────────

    public synchronized RescheduleOutcome rescheduleBooking(String bookingId, String newDate,
                                                             List<Integer> newSeats,
                                                             String requestingUser, String role) {
        List<Booking> bookings = dataStore.loadBookings();
        Booking target = null;
        for (Booking bk : bookings) {
            if (bk.bookingId.equalsIgnoreCase(bookingId)) { target = bk; break; }
        }
        if (target == null) return new RescheduleOutcome(false, null, "Booking not found.");
        if (!"ADMIN".equals(role) && !"OPERATOR".equals(role) && !target.username.equalsIgnoreCase(requestingUser)) {
            return new RescheduleOutcome(false, null, "Access denied.");
        }
        if (!"BOOKED".equals(target.status)) {
            return new RescheduleOutcome(false, null, "Only active BOOKED reservations can be rescheduled.");
        }

        final String targetBusId = target.busId;
        Bus bus = dataStore.loadBuses().stream()
                .filter(b -> b.busId.equalsIgnoreCase(targetBusId))
                .findFirst().orElse(null);
        if (bus == null) return new RescheduleOutcome(false, null, "Associated bus not found.");

        TemporalService.CutoffResult cutoff = TemporalService.isRescheduleAllowed(target.date, bus.depTime, newDate);
        if (!cutoff.allowed() && !"ADMIN".equals(role)) {
            return new RescheduleOutcome(false, null, cutoff.reason());
        }

        List<Integer> desiredSeats = (newSeats != null && !newSeats.isEmpty()) ? newSeats : target.seatNumbers;
        if (desiredSeats.size() != target.seatNumbers.size()) {
            return new RescheduleOutcome(false, null,
                    "Rescheduling must keep the same number of seats (" + target.seatNumbers.size() + ").");
        }

        // Check new date seat availability (excluding current booking if same date)
        for (Booking bk : bookings) {
            if (bk.bookingId.equalsIgnoreCase(bookingId)) continue;
            if (bk.busId.equals(target.busId) && bk.date.equals(newDate) && "BOOKED".equals(bk.status)) {
                for (int s : desiredSeats) {
                    if (bk.seatNumbers.contains(s)) {
                        return new RescheduleOutcome(false, null,
                                "Seat " + s + " is already booked on " + newDate + ". Please choose another seat.");
                    }
                }
            }
        }

        target.date        = newDate;
        target.seatNumbers = new ArrayList<>(desiredSeats);
        target.timestamp   = now();
        dataStore.saveBookings(bookings);

        return new RescheduleOutcome(true, target, "");
    }

    // ── Travel Statistics & Loyalty Points ─────────────────────────────

    public Map<String, Object> getPassengerStats(String username) {
        String today = LocalDate.now().toString();
        List<Booking> myBookings = getBookingsByUser(username);
        List<CancellationRecord> myCancels = getCancellationsByUser(username);

        int upcoming = 0, completed = 0, cancelled = 0;
        double totalSpent = 0.0;
        double paidSpentForPoints = 0.0;
        for (Booking bk : myBookings) {
            if ("BOOKED".equals(bk.status)) {
                boolean isPaid = !"PENDING".equalsIgnoreCase(bk.paymentStatus)
                        && !"FAILED".equalsIgnoreCase(bk.paymentStatus);
                if (isPaid) {
                    totalSpent += bk.farePaid;
                    paidSpentForPoints += bk.farePaid;
                }
                if (bk.date.compareTo(today) >= 0) upcoming++;
                else completed++;
            } else if ("CANCELLED".equals(bk.status)) {
                cancelled++;
            }
        }

        int loyaltyPoints = (int) (paidSpentForPoints / 100.0);
        String tier = loyaltyPoints >= 500 ? "Platinum"
                : loyaltyPoints >= 200 ? "Gold"
                : loyaltyPoints >= 50 ? "Silver"
                : "Bronze";

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalBookings", myBookings.size());
        stats.put("upcomingJourneys", upcoming);
        stats.put("completedJourneys", completed);
        stats.put("cancelledBookings", Math.max(cancelled, myCancels.size()));
        stats.put("totalSpent", Math.round(totalSpent * 100.0) / 100.0);
        stats.put("loyaltyPoints", loyaltyPoints);
        stats.put("loyaltyTier", tier);
        return stats;
    }

    // ── Queries ────────────────────────────────────────────────────────

    public List<Booking> getBookingsByUser(String username) {
        return dataStore.loadBookings().stream()
                .filter(b -> b.username.equalsIgnoreCase(username))
                .sorted(Comparator.comparing((Booking b) -> b.timestamp).reversed())
                .collect(Collectors.toList());
    }

    public Optional<Booking> getBookingById(String bookingId) {
        return dataStore.loadBookings().stream()
                .filter(b -> b.bookingId.equalsIgnoreCase(bookingId))
                .findFirst();
    }

    public Optional<Booking> getBookingByPnr(String pnr) {
        return dataStore.loadBookings().stream()
                .filter(b -> b.pnr.equalsIgnoreCase(pnr))
                .findFirst();
    }

    public List<Booking> getAllBookings() {
        return dataStore.loadBookings().stream()
                .sorted(Comparator.comparing((Booking b) -> b.timestamp).reversed())
                .collect(Collectors.toList());
    }

    public List<Payment> getPaymentsByUser(String username) {
        return dataStore.loadPayments().stream()
                .filter(p -> p.username.equalsIgnoreCase(username))
                .collect(Collectors.toList());
    }

    public List<CancellationRecord> getCancellationsByUser(String username) {
        return dataStore.loadCancellations().stream()
                .filter(c -> c.username.equalsIgnoreCase(username))
                .collect(Collectors.toList());
    }

    public List<CancellationRecord> getAllCancellations() {
        return dataStore.loadCancellations();
    }

    public List<Payment> getAllPayments() {
        return dataStore.loadPayments();
    }

    // ── ID/PNR Generation ──────────────────────────────────────────────

    private String generateBookingId(List<Booking> bookings) {
        String id;
        Set<String> existing = bookings.stream().map(b -> b.bookingId).collect(Collectors.toSet());
        do {
            id = "TXN-" + (10000 + SECURE_RANDOM.nextInt(90000));
        } while (existing.contains(id));
        return id;
    }

    /** Generates a unique cryptographically random 10-character alphanumeric PNR. */
    public static String generateUniquePNR(List<Booking> existingBookings) {
        Set<String> existing = existingBookings == null ? Set.of()
                : existingBookings.stream().map(b -> b.pnr).collect(Collectors.toSet());
        String pnr;
        do {
            StringBuilder sb = new StringBuilder(10);
            for (int i = 0; i < 10; i++) {
                sb.append(PNR_CHARS.charAt(SECURE_RANDOM.nextInt(PNR_CHARS.length())));
            }
            pnr = sb.toString();
        } while (existing.contains(pnr));
        return pnr;
    }

    public static String generatePNR(String date) {
        return generateUniquePNR(null);
    }

    // ── Fare Calculation ───────────────────────────────────────────────

    public double calculateFare(double baseFarePerSeat, int numSeats) {
        double base = baseFarePerSeat * numSeats;
        double tax  = base * 0.05;
        return base + tax;
    }

    public double calculateRefund(double farePaid, String policy) {
        switch (policy == null ? "STANDARD" : policy.toUpperCase()) {
            case "FLEXIBLE": return farePaid;
            case "STRICT":   return farePaid * 0.75;
            default:         return farePaid * 0.90;
        }
    }

    private String now() {
        return java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }
}
