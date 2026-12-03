package com.aeroline.model;

/**
 * Bus – preserved from original Bus.java, extended with intermediate stops,
 * operational days, and automated status support (ACTIVE | DELAYED | CANCELLED | COMPLETED).
 */
public class Bus {
    public String busId           = "";
    public String busName         = "";
    public String busType         = ""; // AC Sleeper | AC Seater | Non-AC Seater | Volvo Multi-Axle | Luxury Sleeper
    public String source          = "";
    public String destination     = "";
    public String depTime         = "";
    public String arrTime         = "";
    public double fare            = 0.0;
    public int    totalSeats      = 0;
    public String status          = "ACTIVE"; // ACTIVE | DELAYED | CANCELLED | COMPLETED | INACTIVE
    public String operatorId      = "";
    public String stops           = ""; // optional comma-separated intermediate stops
    public String operationalDays = ""; // optional comma-separated days/dates (blank = daily)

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

    public boolean isActive() {
        return "ACTIVE".equalsIgnoreCase(status) || "DELAYED".equalsIgnoreCase(status);
    }
}
