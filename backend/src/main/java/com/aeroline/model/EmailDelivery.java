package com.aeroline.model;

/**
 * Tracks email delivery status for all system emails.
 * Flat-file fields: referenceId|email|eventType|status|sentAt|error|attemptCount
 */
public class EmailDelivery {

    public String bookingId; // referenceId (bookingId, username, busId, etc.)
    public String email;
    public String eventType;
    public String status;    // SENT | FAILED | NOT_CONFIGURED | SKIPPED_NO_EMAIL | SKIPPED_UNVERIFIED
    public String sentAt;
    public String error;
    public int    attemptCount;

    public EmailDelivery() {}

    public EmailDelivery(String bookingId, String email, String status, String sentAt, String error) {
        this(bookingId, email, "GENERAL", status, sentAt, error, 1);
    }

    public EmailDelivery(String bookingId, String email, String eventType, String status,
                         String sentAt, String error, int attemptCount) {
        this.bookingId    = bookingId;
        this.email        = email;
        this.eventType    = eventType;
        this.status       = status;
        this.sentAt       = sentAt;
        this.error        = error;
        this.attemptCount = attemptCount;
    }
}
