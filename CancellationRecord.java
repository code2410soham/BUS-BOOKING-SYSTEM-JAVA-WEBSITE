/**
 * CancellationRecord — tracks a booking cancellation and its refund status.
 */
public class CancellationRecord {
    public String cancelRef    = "";
    public String bookingId    = "";
    public String username     = "";
    public double originalFare = 0.0;
    public double refundAmount = 0.0;
    public String refundStatus = "PENDING"; // PENDING | PROCESSED | REJECTED
    public String timestamp    = "";
    public String reason       = "";

    public CancellationRecord() {}

    public CancellationRecord(String cancelRef, String bookingId, String username,
                              double originalFare, double refundAmount,
                              String refundStatus, String timestamp, String reason) {
        this.cancelRef    = cancelRef;
        this.bookingId    = bookingId;
        this.username     = username;
        this.originalFare = originalFare;
        this.refundAmount = refundAmount;
        this.refundStatus = refundStatus;
        this.timestamp    = timestamp;
        this.reason       = reason;
    }
}
