/**
 * WhatsAppDelivery — tracks the WhatsApp ticket delivery status for each booking.
 */
public class WhatsAppDelivery {
    public String deliveryId   = "";
    public String bookingId    = "";
    public String phone        = "";
    public String status       = "PENDING"; // PENDING | SENT | FAILED | UNKNOWN
    public int    attemptCount = 0;
    public String lastAttempt  = "";
    public String notes        = "";

    public WhatsAppDelivery() {}

    public WhatsAppDelivery(String deliveryId, String bookingId, String phone,
                            String status, int attemptCount,
                            String lastAttempt, String notes) {
        this.deliveryId   = deliveryId;
        this.bookingId    = bookingId;
        this.phone        = phone;
        this.status       = status;
        this.attemptCount = attemptCount;
        this.lastAttempt  = lastAttempt;
        this.notes        = notes;
    }
}
