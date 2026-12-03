import java.util.ArrayList;
import java.util.List;

/**
 * Booking — a ticket reservation record.
 */
public class Booking {
    public String         bookingId     = "";
    public String         pnr           = "";   // e.g. PNR-20261124-48291
    public String         username      = "";
    public String         busId         = "";
    public String         date          = "";   // YYYY-MM-DD
    public List<Integer>  seatNumbers   = new ArrayList<>();
    public List<Passenger> passengers   = new ArrayList<>();
    public double         farePaid      = 0.0;
    public String         paymentStatus = "PENDING";   // PENDING | SUCCESSFUL | FAILED | REFUNDED
    public String         paymentRef    = "";
    public String         status        = "BOOKED";    // BOOKED | CANCELLED | PENDING
    public String         timestamp     = "";

    public Booking() {}

    public Booking(String bookingId, String pnr, String username, String busId,
                   String date, List<Integer> seatNumbers, List<Passenger> passengers,
                   double farePaid, String paymentStatus, String paymentRef,
                   String status, String timestamp) {
        this.bookingId     = bookingId;
        this.pnr           = pnr;
        this.username      = username;
        this.busId         = busId;
        this.date          = date;
        this.seatNumbers   = seatNumbers   != null ? seatNumbers   : new ArrayList<>();
        this.passengers    = passengers    != null ? passengers    : new ArrayList<>();
        this.farePaid      = farePaid;
        this.paymentStatus = paymentStatus;
        this.paymentRef    = paymentRef;
        this.status        = status;
        this.timestamp     = timestamp;
    }
}
