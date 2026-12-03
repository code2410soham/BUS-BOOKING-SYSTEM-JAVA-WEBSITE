package com.aeroline.model;

/**
 * Timestamped user activity and security audit record.
 * Flat-file format: timestamp|username|role|action|details
 */
public class AuditLog {
    public String timestamp = "";
    public String username  = "";
    public String role      = "";
    public String action    = "";
    public String details   = "";

    public AuditLog() {}

    public AuditLog(String timestamp, String username, String role, String action, String details) {
        this.timestamp = timestamp;
        this.username  = username;
        this.role      = role;
        this.action    = action;
        this.details   = details;
    }
}
