package com.aeroline.model;

/**
 * Represents a time-limited OTP for password reset.
 * Fields preserved in flat-file: email|hashedOtp|expiresAt|used|createdAt|attempts
 */
public class OtpRecord {

    public String  email;
    public String  hashedOtp;    // PBKDF2-hashed OTP – never stored plain
    public long    expiresAt;    // epoch-millis
    public boolean used;
    public long    createdAt;    // epoch-millis
    public int     attempts;     // failed verification attempts

    public OtpRecord() {}

    public OtpRecord(String email, String hashedOtp, long expiresAt, boolean used, long createdAt, int attempts) {
        this.email     = email;
        this.hashedOtp = hashedOtp;
        this.expiresAt = expiresAt;
        this.used      = used;
        this.createdAt = createdAt;
        this.attempts  = attempts;
    }

    public boolean isExpired() {
        return System.currentTimeMillis() > expiresAt;
    }
}
