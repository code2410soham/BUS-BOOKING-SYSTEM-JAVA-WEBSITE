/**
 * RouteRequest — a customer's request to add a new bus route.
 */
public class RouteRequest {
    public String requestId     = "";
    public String username      = "";
    public String source        = "";
    public String destination   = "";
    public String preferredTime = "";
    public String notes         = "";
    public String status        = "PENDING"; // PENDING | APPROVED | REJECTED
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
