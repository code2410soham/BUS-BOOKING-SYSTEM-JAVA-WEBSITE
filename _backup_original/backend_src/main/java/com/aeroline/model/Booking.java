package com.aeroline.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Booking – preserved from original Booking.java.
 */
public class Booking {
    public String         bookingId     = "";
    public String         pnr           = "";
    public String         username      = "";
    public String         busId         = "";
    public String         date          = "";
    public List<Integer>  seatNumbers   = new ArrayList<>();
    public List<Passenger> passengers   = new ArrayList<>();
    public double         farePaid      = 0.0;
    public String         paymentStatus = "PENDING";
    public String         paymentRef    = "";
    public String         status        = "BOOKED";
    public String         timestamp     = "";

    public Booking() {}

    public Booking(String bookingId, String pnr, String username, String busId,
                   String date, List<Integer> seatNumbers, List<Passenger> passengers,
                   double farePaid, String paymentStatus, String paymentRef,
                   String status, String timestamp) {
        this.bookingId     = bookingId;
        this.pnr           = pnr;
        this.username      = username;
        this.busId         = busId;
        this.date          = date;
        this.seatNumbers   = seatNumbers   != null ? seatNumbers   : new ArrayList<>();
        this.passengers    = passengers    != null ? passengers    : new ArrayList<>();
        this.farePaid      = farePaid;
        this.paymentStatus = paymentStatus;
        this.paymentRef    = paymentRef;
        this.status        = status;
        this.timestamp     = timestamp;
    }
}
