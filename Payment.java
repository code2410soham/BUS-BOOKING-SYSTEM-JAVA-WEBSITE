/**
 * Payment — records a payment transaction for a booking.
 */
public class Payment {
    public String paymentRef = "";
    public String bookingId  = "";
    public String username   = "";
    public double amount     = 0.0;
    public String method     = "";  // UPI | CARD | NETBANKING | CASH
    public String status     = "PENDING"; // PENDING | SUCCESSFUL | FAILED | REFUNDED
    public String timestamp  = "";
    public String notes      = "";

    public Payment() {}

    public Payment(String paymentRef, String bookingId, String username,
                   double amount, String method, String status,
                   String timestamp, String notes) {
        this.paymentRef = paymentRef;
        this.bookingId  = bookingId;
        this.username   = username;
        this.amount     = amount;
        this.method     = method;
        this.status     = status;
        this.timestamp  = timestamp;
        this.notes      = notes;
    }
}
