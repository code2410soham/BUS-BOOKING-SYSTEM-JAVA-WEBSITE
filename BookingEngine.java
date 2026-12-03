import java.util.*;

/**
 * BookingEngine — thread-safe seat reservation and booking logic.
 * All seat-critical methods are synchronized to prevent double-booking.
 */
public class BookingEngine {

    private final List<Booking> bookings;
    private static final Random RANDOM = new Random();

    public BookingEngine(List<Booking> bookings) {
        this.bookings = bookings;
    }

    // ── Seat queries ─────────────────────────────────────────────────

    /** Returns the set of occupied seat numbers for a given bus on a given date. */
    public synchronized Set<Integer> getOccupiedSeats(String busId, String date) {
        Set<Integer> occupied = new HashSet<>();
        for (Booking bk : bookings) {
            if (bk.busId.equals(busId) && bk.date.equals(date)
                    && "BOOKED".equals(bk.status)) {
                occupied.addAll(bk.seatNumbers);
            }
        }
        return occupied;
    }

    /** Returns true if the specific seat is currently available. */
    public synchronized boolean isSeatAvailable(String busId, String date, int seatNum) {
        return !getOccupiedSeats(busId, date).contains(seatNum);
    }

    /**
     * Atomically verifies all requested seats are free and adds the booking.
     * Returns false (and does NOT add) if any seat conflict is detected.
     * The caller must call saveBookings() after a successful reservation.
     */
    public synchronized boolean reserveSeats(Booking newBooking) {
        Set<Integer> occupied = getOccupiedSeats(newBooking.busId, newBooking.date);
        for (int seat : newBooking.seatNumbers) {
            if (occupied.contains(seat)) return false;
        }
        bookings.add(newBooking);
        return true;
    }

    // ── ID generation ────────────────────────────────────────────────

    /** Generates a unique booking transaction ID. */
    public String generateBookingId() {
        String id;
        do {
            id = "TXN-" + (10000 + RANDOM.nextInt(90000));
        } while (bookingIdExists(id));
        return id;
    }

    private boolean bookingIdExists(String id) {
        for (Booking bk : bookings) {
            if (bk.bookingId.equals(id)) return true;
        }
        return false;
    }

    // ── Fare calculation ─────────────────────────────────────────────

    /**
     * Calculates total fare including 5% GST.
     * @param baseFarePerSeat fare per seat (pre-tax)
     * @param numSeats        number of seats
     * @return total fare (rounded to 2 dp conceptually)
     */
    public double calculateFare(double baseFarePerSeat, int numSeats) {
        double base  = baseFarePerSeat * numSeats;
        double tax   = base * 0.05;
        return base + tax;
    }

    /**
     * Calculates refund amount based on the cancellation policy.
     * @param farePaid  total fare paid
     * @param policy    "STANDARD" (90%), "FLEXIBLE" (100%), "STRICT" (75%)
     */
    public double calculateRefund(double farePaid, String policy) {
        switch (policy == null ? "STANDARD" : policy.toUpperCase()) {
            case "FLEXIBLE": return farePaid;
            case "STRICT":   return farePaid * 0.75;
            default:         return farePaid * 0.90;  // STANDARD
        }
    }
}
