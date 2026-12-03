package com.aeroline.model;

/**
 * Tracks email delivery status for booking confirmations.
 * Flat-file fields: bookingId|email|status|sentAt|error
 */
public class EmailDelivery {

    public String bookingId;
    public String email;
    public String status;    // SENT | FAILED | SKIPPED
    public String sentAt;
    public String error;     // last error message (empty if none)

    public EmailDelivery() {}

    public EmailDelivery(String bookingId, String email, String status, String sentAt, String error) {
        this.bookingId = bookingId;
        this.email     = email;
        this.status    = status;
        this.sentAt    = sentAt;
        this.error     = error;
    }
}
