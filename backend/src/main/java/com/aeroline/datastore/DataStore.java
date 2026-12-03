package com.aeroline.datastore;

import com.aeroline.model.*;
import com.aeroline.util.PathResolver;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.File;
import java.util.*;
import java.util.stream.Collectors;

/**
 * DataStore – PostgreSQL-backed persistence via JdbcTemplate.
 * Preserves all existing model types, method signatures, and encoding formats
 * while providing ACID transactions, foreign keys, and cloud persistence.
 */
@Component
public class DataStore {

    private final JdbcTemplate jdbc;
    private final String dataDir;

    @Autowired
    public DataStore(JdbcTemplate jdbc, @Value("${aeroline.data-dir:../data}") String dataDir) {
        this.jdbc = jdbc;
        this.dataDir = PathResolver.resolveDataDir(dataDir);
        new File(this.dataDir).mkdirs();
    }

    // Convenience constructor for standalone unit tests without Spring context
    public DataStore(String dataDir) {
        this.dataDir = PathResolver.resolveDataDir(dataDir);
        new File(this.dataDir).mkdirs();
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:unit_ds_" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "sa", "");
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();
        this.jdbc = new JdbcTemplate(ds);
    }

    public String getDataDir() {
        return dataDir;
    }

    // ══════════════════════════════════════════════════════════════════
    //  USERS
    // ══════════════════════════════════════════════════════════════════

    public List<User> loadUsers() {
        return jdbc.query(
                "SELECT username, password_hash, full_name, phone, email, email_verified, address, role, failed_attempts, lockout_until, created_at, last_login FROM users ORDER BY created_at, username",
                (rs, rowNum) -> {
                    User u = new User();
                    u.username       = rs.getString("username");
                    u.passwordHash   = rs.getString("password_hash");
                    u.fullName       = rs.getString("full_name");
                    u.phone          = rs.getString("phone");
                    u.email          = rs.getString("email");
                    u.emailVerified  = rs.getBoolean("email_verified");
                    u.address        = rs.getString("address");
                    u.role           = rs.getString("role");
                    u.failedAttempts = rs.getInt("failed_attempts");
                    u.lockoutUntil   = rs.getLong("lockout_until");
                    u.createdAt      = rs.getString("created_at");
                    u.lastLogin      = rs.getString("last_login");
                    return u;
                });
    }

    @Transactional
    public void saveUsers(List<User> users) {
        Set<String> keep = new HashSet<>();
        for (User u : users) {
            keep.add(u.username);
            int updated = jdbc.update(
                    "UPDATE users SET password_hash=?, full_name=?, phone=?, email=?, email_verified=?, address=?, role=?, failed_attempts=?, lockout_until=?, created_at=?, last_login=? WHERE username=?",
                    s(u.passwordHash), s(u.fullName), s(u.phone), s(u.email), u.emailVerified,
                    s(u.address), s(u.role), u.failedAttempts, u.lockoutUntil, s(u.createdAt), s(u.lastLogin), s(u.username));
            if (updated == 0) {
                jdbc.update(
                        "INSERT INTO users (username, password_hash, full_name, phone, email, email_verified, address, role, failed_attempts, lockout_until, created_at, last_login) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                        s(u.username), s(u.passwordHash), s(u.fullName), s(u.phone), s(u.email), u.emailVerified,
                        s(u.address), s(u.role), u.failedAttempts, u.lockoutUntil, s(u.createdAt), s(u.lastLogin));
            }
        }
        deleteMissing("users", "username", keep);
    }

    // ══════════════════════════════════════════════════════════════════
    //  BUSES
    // ══════════════════════════════════════════════════════════════════

    public List<Bus> loadBuses() {
        return jdbc.query(
                "SELECT bus_id, bus_name, bus_type, source, destination, dep_time, arr_time, fare, total_seats, status, operator_id, stops, operational_days FROM buses ORDER BY bus_id",
                (rs, rowNum) -> {
                    Bus b = new Bus();
                    b.busId           = rs.getString("bus_id");
                    b.busName         = rs.getString("bus_name");
                    b.busType         = rs.getString("bus_type");
                    b.source          = rs.getString("source");
                    b.destination     = rs.getString("destination");
                    b.depTime         = rs.getString("dep_time");
                    b.arrTime         = rs.getString("arr_time");
                    b.fare            = rs.getDouble("fare");
                    b.totalSeats      = rs.getInt("total_seats");
                    b.status          = rs.getString("status");
                    b.operatorId      = rs.getString("operator_id");
                    b.stops           = rs.getString("stops");
                    b.operationalDays = rs.getString("operational_days");
                    return b;
                });
    }

    @Transactional
    public void saveBuses(List<Bus> buses) {
        Set<String> keep = new HashSet<>();
        for (Bus b : buses) {
            keep.add(b.busId);
            int updated = jdbc.update(
                    "UPDATE buses SET bus_name=?, bus_type=?, source=?, destination=?, dep_time=?, arr_time=?, fare=?, total_seats=?, status=?, operator_id=?, stops=?, operational_days=? WHERE bus_id=?",
                    s(b.busName), s(b.busType), s(b.source), s(b.destination), s(b.depTime), s(b.arrTime),
                    b.fare, b.totalSeats, s(b.status), s(b.operatorId), s(b.stops), s(b.operationalDays), s(b.busId));
            if (updated == 0) {
                jdbc.update(
                        "INSERT INTO buses (bus_id, bus_name, bus_type, source, destination, dep_time, arr_time, fare, total_seats, status, operator_id, stops, operational_days) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                        s(b.busId), s(b.busName), s(b.busType), s(b.source), s(b.destination), s(b.depTime), s(b.arrTime),
                        b.fare, b.totalSeats, s(b.status), s(b.operatorId), s(b.stops), s(b.operationalDays));
            }
        }
        deleteMissing("buses", "bus_id", keep);
    }

    // ══════════════════════════════════════════════════════════════════
    //  BOOKINGS
    // ══════════════════════════════════════════════════════════════════

    public List<Booking> loadBookings() {
        return jdbc.query(
                "SELECT booking_id, pnr, username, bus_id, journey_date, seat_numbers, passengers_data, fare_paid, payment_status, payment_ref, status, created_at FROM bookings ORDER BY created_at, booking_id",
                (rs, rowNum) -> {
                    Booking bk = new Booking();
                    bk.bookingId     = rs.getString("booking_id");
                    bk.pnr           = rs.getString("pnr");
                    bk.username      = rs.getString("username");
                    bk.busId         = rs.getString("bus_id");
                    bk.date          = rs.getString("journey_date");
                    bk.seatNumbers   = parseSeats(rs.getString("seat_numbers"));
                    bk.passengers    = parsePassengers(rs.getString("passengers_data"));
                    bk.farePaid      = rs.getDouble("fare_paid");
                    bk.paymentStatus = rs.getString("payment_status");
                    bk.paymentRef    = rs.getString("payment_ref");
                    bk.status        = rs.getString("status");
                    bk.timestamp     = rs.getString("created_at");
                    return bk;
                });
    }

    @Transactional
    public void saveBookings(List<Booking> bookings) {
        Set<String> keep = new HashSet<>();
        for (Booking bk : bookings) {
            keep.add(bk.bookingId);
            String seats = encodeSeats(bk.seatNumbers);
            String pax   = encodePassengers(bk.passengers);
            int updated = jdbc.update(
                    "UPDATE bookings SET pnr=?, username=?, bus_id=?, journey_date=?, seat_numbers=?, passengers_data=?, fare_paid=?, payment_status=?, payment_ref=?, status=?, created_at=? WHERE booking_id=?",
                    s(bk.pnr), s(bk.username), s(bk.busId), s(bk.date), seats, pax,
                    bk.farePaid, s(bk.paymentStatus), s(bk.paymentRef), s(bk.status), s(bk.timestamp), s(bk.bookingId));
            if (updated == 0) {
                jdbc.update(
                        "INSERT INTO bookings (booking_id, pnr, username, bus_id, journey_date, seat_numbers, passengers_data, fare_paid, payment_status, payment_ref, status, created_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                        s(bk.bookingId), s(bk.pnr), s(bk.username), s(bk.busId), s(bk.date), seats, pax,
                        bk.farePaid, s(bk.paymentStatus), s(bk.paymentRef), s(bk.status), s(bk.timestamp));
            }
        }
        deleteMissing("bookings", "booking_id", keep);
    }

    // ══════════════════════════════════════════════════════════════════
    //  PAYMENTS
    // ══════════════════════════════════════════════════════════════════

    public List<Payment> loadPayments() {
        return jdbc.query(
                "SELECT payment_ref, booking_id, username, amount, method, status, created_at, notes FROM payments ORDER BY created_at, payment_ref",
                (rs, rowNum) -> new Payment(
                        rs.getString("payment_ref"),
                        rs.getString("booking_id"),
                        rs.getString("username"),
                        rs.getDouble("amount"),
                        rs.getString("method"),
                        rs.getString("status"),
                        rs.getString("created_at"),
                        rs.getString("notes")
                ));
    }

    @Transactional
    public void savePayments(List<Payment> payments) {
        Set<String> keep = new HashSet<>();
        for (Payment pay : payments) {
            keep.add(pay.paymentRef);
            int updated = jdbc.update(
                    "UPDATE payments SET booking_id=?, username=?, amount=?, method=?, status=?, created_at=?, notes=? WHERE payment_ref=?",
                    s(pay.bookingId), s(pay.username), pay.amount, s(pay.method), s(pay.status),
                    s(pay.timestamp), s(pay.notes), s(pay.paymentRef));
            if (updated == 0) {
                jdbc.update(
                        "INSERT INTO payments (payment_ref, booking_id, username, amount, method, status, created_at, notes) VALUES (?,?,?,?,?,?,?,?)",
                        s(pay.paymentRef), s(pay.bookingId), s(pay.username), pay.amount, s(pay.method),
                        s(pay.status), s(pay.timestamp), s(pay.notes));
            }
        }
        deleteMissing("payments", "payment_ref", keep);
    }

    // ══════════════════════════════════════════════════════════════════
    //  CANCELLATIONS
    // ══════════════════════════════════════════════════════════════════

    public List<CancellationRecord> loadCancellations() {
        return jdbc.query(
                "SELECT cancel_ref, booking_id, username, original_fare, refund_amount, refund_status, created_at, reason FROM cancellations ORDER BY created_at, cancel_ref",
                (rs, rowNum) -> new CancellationRecord(
                        rs.getString("cancel_ref"),
                        rs.getString("booking_id"),
                        rs.getString("username"),
                        rs.getDouble("original_fare"),
                        rs.getDouble("refund_amount"),
                        rs.getString("refund_status"),
                        rs.getString("created_at"),
                        rs.getString("reason")
                ));
    }

    @Transactional
    public void saveCancellations(List<CancellationRecord> records) {
        Set<String> keep = new HashSet<>();
        for (CancellationRecord cr : records) {
            keep.add(cr.cancelRef);
            int updated = jdbc.update(
                    "UPDATE cancellations SET booking_id=?, username=?, original_fare=?, refund_amount=?, refund_status=?, created_at=?, reason=? WHERE cancel_ref=?",
                    s(cr.bookingId), s(cr.username), cr.originalFare, cr.refundAmount, s(cr.refundStatus),
                    s(cr.timestamp), s(cr.reason), s(cr.cancelRef));
            if (updated == 0) {
                jdbc.update(
                        "INSERT INTO cancellations (cancel_ref, booking_id, username, original_fare, refund_amount, refund_status, created_at, reason) VALUES (?,?,?,?,?,?,?,?)",
                        s(cr.cancelRef), s(cr.bookingId), s(cr.username), cr.originalFare, cr.refundAmount,
                        s(cr.refundStatus), s(cr.timestamp), s(cr.reason));
            }
        }
        deleteMissing("cancellations", "cancel_ref", keep);
    }

    // ══════════════════════════════════════════════════════════════════
    //  WHATSAPP DELIVERIES
    // ══════════════════════════════════════════════════════════════════

    public List<WhatsAppDelivery> loadDeliveries() {
        return jdbc.query(
                "SELECT delivery_id, booking_id, phone, status, attempt_count, last_attempt, notes FROM whatsapp_deliveries ORDER BY last_attempt DESC, delivery_id",
                (rs, rowNum) -> new WhatsAppDelivery(
                        rs.getString("delivery_id"),
                        rs.getString("booking_id"),
                        rs.getString("phone"),
                        rs.getString("status"),
                        rs.getInt("attempt_count"),
                        rs.getString("last_attempt"),
                        rs.getString("notes")
                ));
    }

    @Transactional
    public void saveDeliveries(List<WhatsAppDelivery> deliveries) {
        Set<String> keep = new HashSet<>();
        for (WhatsAppDelivery d : deliveries) {
            keep.add(d.deliveryId);
            int updated = jdbc.update(
                    "UPDATE whatsapp_deliveries SET booking_id=?, phone=?, status=?, attempt_count=?, last_attempt=?, notes=? WHERE delivery_id=?",
                    s(d.bookingId), s(d.phone), s(d.status), d.attemptCount, s(d.lastAttempt), s(d.notes), s(d.deliveryId));
            if (updated == 0) {
                jdbc.update(
                        "INSERT INTO whatsapp_deliveries (delivery_id, booking_id, phone, status, attempt_count, last_attempt, notes, message_body) VALUES (?,?,?,?,?,?,?,?)",
                        s(d.deliveryId), s(d.bookingId), s(d.phone), s(d.status), d.attemptCount, s(d.lastAttempt), s(d.notes), "");
            }
        }
        deleteMissing("whatsapp_deliveries", "delivery_id", keep);
    }

    // ══════════════════════════════════════════════════════════════════
    //  ROUTE REQUESTS
    // ══════════════════════════════════════════════════════════════════

    public List<RouteRequest> loadRouteRequests() {
        return jdbc.query(
                "SELECT request_id, username, source, destination, preferred_time, notes, status, created_at, admin_reply FROM route_requests ORDER BY created_at DESC, request_id",
                (rs, rowNum) -> new RouteRequest(
                        rs.getString("request_id"),
                        rs.getString("username"),
                        rs.getString("source"),
                        rs.getString("destination"),
                        rs.getString("preferred_time"),
                        rs.getString("notes"),
                        rs.getString("status"),
                        rs.getString("created_at"),
                        rs.getString("admin_reply")
                ));
    }

    @Transactional
    public void saveRouteRequests(List<RouteRequest> requests) {
        Set<String> keep = new HashSet<>();
        for (RouteRequest rr : requests) {
            keep.add(rr.requestId);
            int updated = jdbc.update(
                    "UPDATE route_requests SET username=?, source=?, destination=?, preferred_time=?, notes=?, status=?, created_at=?, admin_reply=? WHERE request_id=?",
                    s(rr.username), s(rr.source), s(rr.destination), s(rr.preferredTime), s(rr.notes),
                    s(rr.status), s(rr.timestamp), s(rr.adminReply), s(rr.requestId));
            if (updated == 0) {
                jdbc.update(
                        "INSERT INTO route_requests (request_id, username, source, destination, preferred_time, notes, status, created_at, admin_reply) VALUES (?,?,?,?,?,?,?,?,?)",
                        s(rr.requestId), s(rr.username), s(rr.source), s(rr.destination), s(rr.preferredTime),
                        s(rr.notes), s(rr.status), s(rr.timestamp), s(rr.adminReply));
            }
        }
        deleteMissing("route_requests", "request_id", keep);
    }

    // ══════════════════════════════════════════════════════════════════
    //  Helpers
    // ══════════════════════════════════════════════════════════════════

    private void deleteMissing(String table, String pkCol, Set<String> keep) {
        if (keep.isEmpty()) {
            jdbc.update("DELETE FROM " + table);
            return;
        }
        String placeholders = keep.stream().map(k -> "?").collect(Collectors.joining(","));
        jdbc.update("DELETE FROM " + table + " WHERE " + pkCol + " NOT IN (" + placeholders + ")", keep.toArray());
    }

    private String s(String input) {
        return input == null ? "" : input;
    }

    private int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private List<Integer> parseSeats(String s) {
        List<Integer> seats = new ArrayList<>();
        if (s == null || s.isEmpty()) return seats;
        for (String part : s.split(",", -1)) {
            part = part.trim();
            if (!part.isEmpty()) {
                try { seats.add(Integer.parseInt(part)); } catch (NumberFormatException ignored) {}
            }
        }
        return seats;
    }

    private String encodeSeats(List<Integer> seats) {
        if (seats == null || seats.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < seats.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(seats.get(i));
        }
        return sb.toString();
    }

    private List<Passenger> parsePassengers(String s) {
        List<Passenger> list = new ArrayList<>();
        if (s == null || s.isEmpty()) return list;
        for (String part : s.split(";", -1)) {
            part = part.trim();
            if (part.isEmpty()) continue;
            String[] pp = part.split(":", -1);
            if (pp.length >= 3) {
                Passenger p = new Passenger();
                p.name   = pp[0];
                p.age    = parseInt(pp[1], 0);
                p.gender = pp[2].isEmpty() ? 'O' : pp[2].charAt(0);
                list.add(p);
            }
        }
        return list;
    }

    private String encodePassengers(List<Passenger> passengers) {
        if (passengers == null || passengers.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < passengers.size(); i++) {
            if (i > 0) sb.append(";");
            Passenger p = passengers.get(i);
            String name = p.name == null ? "" : p.name.replace("|", "").replace(":", "").replace(";", "");
            sb.append(name).append(":").append(p.age).append(":").append(p.gender);
        }
        return sb.toString();
    }
}
