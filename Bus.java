/**
 * Bus — represents a bus route/schedule.
 */
public class Bus {
    public String busId       = "";
    public String busName     = "";
    public String busType     = ""; // AC Seater | Non-AC Seater | AC Sleeper | Non-AC Sleeper
    public String source      = "";
    public String destination = "";
    public String depTime     = ""; // e.g. "08:00 AM"
    public String arrTime     = ""; // e.g. "02:00 PM"
    public double fare        = 0.0;
    public int    totalSeats  = 0;
    public String status      = "ACTIVE"; // ACTIVE | INACTIVE
    public String operatorId  = ""; // username of managing operator (optional)

    public Bus() {}

    public Bus(String busId, String busName, String busType, String source,
               String destination, String depTime, String arrTime,
               double fare, int totalSeats) {
        this.busId       = busId;
        this.busName     = busName;
        this.busType     = busType;
        this.source      = source;
        this.destination = destination;
        this.depTime     = depTime;
        this.arrTime     = arrTime;
        this.fare        = fare;
        this.totalSeats  = totalSeats;
        this.status      = "ACTIVE";
    }

    public Bus(String busId, String busName, String busType, String source,
               String destination, String depTime, String arrTime,
               double fare, int totalSeats, String status, String operatorId) {
        this(busId, busName, busType, source, destination, depTime, arrTime, fare, totalSeats);
        this.status     = status;
        this.operatorId = operatorId;
    }

    public boolean isActive() {
        return "ACTIVE".equalsIgnoreCase(status);
    }
}
