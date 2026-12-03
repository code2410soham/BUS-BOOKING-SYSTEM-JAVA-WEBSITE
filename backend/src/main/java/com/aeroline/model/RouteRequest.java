package com.aeroline.model;

/**
 * RouteRequest – preserved from original RouteRequest.java.
 */
public class RouteRequest {
    public String requestId     = "";
    public String username      = "";
    public String source        = "";
    public String destination   = "";
    public String preferredTime = "";
    public String notes         = "";
    public String status        = "PENDING";
    public String timestamp     = "";
    public String adminReply    = "";

    public RouteRequest() {}

    public RouteRequest(String requestId, String username, String source,
                        String destination, String preferredTime, String notes,
                        String status, String timestamp, String adminReply) {
        this.requestId     = requestId;
        this.username      = username;
        this.source        = source;
        this.destination   = destination;
        this.preferredTime = preferredTime;
        this.notes         = notes;
        this.status        = status;
        this.timestamp     = timestamp;
        this.adminReply    = adminReply;
    }
}
