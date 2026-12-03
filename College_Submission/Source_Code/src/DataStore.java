import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * DataStore — thread-safe flat-file persistence for all system data.
 * Uses pipe '|' as the primary delimiter.
 * Automatically migrates old file formats to the new schema.
 */
public class DataStore {

    // ── File paths ──────────────────────────────────────────────────────
    public static final String USERS_FILE         = "users.txt";
    public static final String BUSES_FILE         = "buses.txt";
    public static final String BOOKINGS_FILE      = "bookings.txt";
    public static final String PAYMENTS_FILE      = "payments.txt";
    public static final String CANCELLATIONS_FILE = "cancellations.txt";
    public static final String DELIVERIES_FILE    = "whatsapp_deliveries.txt";
    public static final String ROUTE_REQ_FILE     = "route_requests.txt";

    // ═══════════════════════════════════════════════════════════════════
    //  USERS
    // ═══════════════════════════════════════════════════════════════════

    public synchronized List<User> loadUsers() {
        List<User> list = new ArrayList<>();
        File f = new File(USERS_FILE);
        if (!f.exists()) return list;
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] p = line.split("\\|", -1);
                User u = new User();
                if (p.length >= 10) {
                    // New 10-field format
                    u.username       = p[0];
                    u.passwordHash   = p[1];
                    u.fullName       = p[2];
                    u.phone          = p[3];
                    u.email          = p[4];
                    u.role           = p[5];
                    u.failedAttempts = parseInt(p[6], 0);
                    u.lockoutUntil   = parseLong(p[7], 0L);
                    u.createdAt      = p[8];
                    u.lastLogin      = p[9];
                } else if (p.length == 5) {
                    // Legacy 5-field format: migrate
                    u.username     = p[0];
                    u.passwordHash = p[1];
                    u.fullName     = p[2];
                    u.phone        = p[3];
                    u.role         = p[4];
                    u.createdAt    = ConsoleUtils.getCurrentTimestamp();
                } else {
                    continue; // skip malformed lines
                }
                list.add(u);
            }
        } catch (IOException ignored) {}
        return list;
    }

    public synchronized void saveUsers(List<User> users) {
        try (PrintWriter w = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(USERS_FILE, false), StandardCharsets.UTF_8))) {
            for (User u : users) {
                w.println(s(u.username) + "|" + s(u.passwordHash) + "|" + s(u.fullName) + "|"
                        + s(u.phone) + "|" + s(u.email) + "|" + s(u.role) + "|"
                        + u.failedAttempts + "|" + u.lockoutUntil + "|"
                        + s(u.createdAt) + "|" + s(u.lastLogin));
            }
        } catch (IOException ignored) {}
    }

    // ═══════════════════════════════════════════════════════════════════
    //  BUSES
    // ═══════════════════════════════════════════════════════════════════

    public synchronized List<Bus> loadBuses() {
        List<Bus> list = new ArrayList<>();
        File f = new File(BUSES_FILE);
        if (!f.exists()) return list;
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] p = line.split("\\|", -1);
                Bus b = new Bus();
                if (p.length >= 11) {
                    b.busId       = p[0];
                    b.busName     = p[1];
                    b.busType     = p[2];
                    b.source      = p[3];
                    b.destination = p[4];
                    b.depTime     = p[5];
                    b.arrTime     = p[6];
                    b.fare        = parseDouble(p[7], 0.0);
                    b.totalSeats  = parseInt(p[8], 0);
                    b.status      = p[9].isEmpty() ? "ACTIVE" : p[9];
                    b.operatorId  = p[10];
                } else if (p.length == 9) {
                    // Legacy 9-field — migrate
                    b.busId       = p[0];
                    b.busName     = p[1];
                    b.busType     = p[2];
                    b.source      = p[3];
                    b.destination = p[4];
                    b.depTime     = p[5];
                    b.arrTime     = p[6];
                    b.fare        = parseDouble(p[7], 0.0);
                    b.totalSeats  = parseInt(p[8], 0);
                    b.status      = "ACTIVE";
                } else {
                    continue;
                }
                list.add(b);
            }
        } catch (IOException ignored) {}
        return list;
    }

    public synchronized void saveBuses(List<Bus> buses) {
        try (PrintWriter w = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(BUSES_FILE, false), StandardCharsets.UTF_8))) {
            for (Bus b : buses) {
                w.println(s(b.busId) + "|" + s(b.busName) + "|" + s(b.busType) + "|"
                        + s(b.source) + "|" + s(b.destination) + "|"
                        + s(b.depTime) + "|" + s(b.arrTime) + "|"
                        + String.format(Locale.US, "%.2f", b.fare) + "|"
                        + b.totalSeats + "|" + s(b.status) + "|" + s(b.operatorId));
            }
        } catch (IOException ignored) {}
    }

    // ═══════════════════════════════════════════════════════════════════
    //  BOOKINGS
    // ═══════════════════════════════════════════════════════════════════

    public synchronized List<Booking> loadBookings() {
        List<Booking> list = new ArrayList<>();
        File f = new File(BOOKINGS_FILE);
        if (!f.exists()) return list;
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] p = line.split("\\|", -1);
                Booking bk = new Booking();
                if (p.length >= 12) {
                    // New 12-field format
                    bk.bookingId     = p[0];
                    bk.pnr           = p[1];
                    bk.username      = p[2];
                    bk.busId         = p[3];
                    bk.date          = p[4];
                    bk.seatNumbers   = parseSeats(p[5]);
                    bk.passengers    = parsePassengers(p[6]);
                    bk.farePaid      = parseDouble(p[7], 0.0);
                    bk.paymentStatus = p[8].isEmpty() ? "SUCCESSFUL" : p[8];
                    bk.paymentRef    = p[9];
                    bk.status        = p[10];
                    bk.timestamp     = p[11];
                } else if (p.length >= 9) {
                    // Legacy 9-field — migrate
                    bk.bookingId     = p[0];
                    bk.pnr           = TicketService.generatePNRFromId(p[0]);
                    bk.username      = p[1];
                    bk.busId         = p[2];
                    bk.date          = p[3];
                    bk.seatNumbers   = parseSeats(p[4]);
                    bk.passengers    = parsePassengers(p[5]);
                    bk.farePaid      = parseDouble(p[6], 0.0);
                    bk.paymentStatus = "SUCCESSFUL";
                    bk.paymentRef    = "LEGACY";
                    bk.status        = p[7];
                    bk.timestamp     = p[8];
                } else {
                    continue;
                }
                list.add(bk);
            }
        } catch (IOException ignored) {}
        return list;
    }

    public synchronized void saveBookings(List<Booking> bookings) {
        try (PrintWriter w = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(BOOKINGS_FILE, false), StandardCharsets.UTF_8))) {
            for (Booking bk : bookings) {
                String seats = encodeSeats(bk.seatNumbers);
                String pass  = encodePassengers(bk.passengers);
                w.println(s(bk.bookingId) + "|" + s(bk.pnr) + "|" + s(bk.username) + "|"
                        + s(bk.busId) + "|" + s(bk.date) + "|" + seats + "|" + pass + "|"
                        + String.format(Locale.US, "%.2f", bk.farePaid) + "|"
                        + s(bk.paymentStatus) + "|" + s(bk.paymentRef) + "|"
                        + s(bk.status) + "|" + s(bk.timestamp));
            }
        } catch (IOException ignored) {}
    }

    // ═══════════════════════════════════════════════════════════════════
    //  PAYMENTS
    // ═══════════════════════════════════════════════════════════════════

    public synchronized List<Payment> loadPayments() {
        List<Payment> list = new ArrayList<>();
        File f = new File(PAYMENTS_FILE);
        if (!f.exists()) return list;
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] p = line.split("\\|", -1);
                if (p.length < 8) continue;
                Payment pay = new Payment();
                pay.paymentRef = p[0];
                pay.bookingId  = p[1];
                pay.username   = p[2];
                pay.amount     = parseDouble(p[3], 0.0);
                pay.method     = p[4];
                pay.status     = p[5];
                pay.timestamp  = p[6];
                pay.notes      = p[7];
                list.add(pay);
            }
        } catch (IOException ignored) {}
        return list;
    }

    public synchronized void savePayments(List<Payment> payments) {
        try (PrintWriter w = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(PAYMENTS_FILE, false), StandardCharsets.UTF_8))) {
            for (Payment pay : payments) {
                w.println(s(pay.paymentRef) + "|" + s(pay.bookingId) + "|" + s(pay.username) + "|"
                        + String.format(Locale.US, "%.2f", pay.amount) + "|"
                        + s(pay.method) + "|" + s(pay.status) + "|"
                        + s(pay.timestamp) + "|" + s(pay.notes));
            }
        } catch (IOException ignored) {}
    }

    // ═══════════════════════════════════════════════════════════════════
    //  CANCELLATIONS
    // ═══════════════════════════════════════════════════════════════════

    public synchronized List<CancellationRecord> loadCancellations() {
        List<CancellationRecord> list = new ArrayList<>();
        File f = new File(CANCELLATIONS_FILE);
        if (!f.exists()) return list;
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] p = line.split("\\|", -1);
                if (p.length < 8) continue;
                CancellationRecord cr = new CancellationRecord();
                cr.cancelRef    = p[0];
                cr.bookingId    = p[1];
                cr.username     = p[2];
                cr.originalFare = parseDouble(p[3], 0.0);
                cr.refundAmount = parseDouble(p[4], 0.0);
                cr.refundStatus = p[5];
                cr.timestamp    = p[6];
                cr.reason       = p[7];
                list.add(cr);
            }
        } catch (IOException ignored) {}
        return list;
    }

    public synchronized void saveCancellations(List<CancellationRecord> records) {
        try (PrintWriter w = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(CANCELLATIONS_FILE, false), StandardCharsets.UTF_8))) {
            for (CancellationRecord cr : records) {
                w.println(s(cr.cancelRef) + "|" + s(cr.bookingId) + "|" + s(cr.username) + "|"
                        + String.format(Locale.US, "%.2f", cr.originalFare) + "|"
                        + String.format(Locale.US, "%.2f", cr.refundAmount) + "|"
                        + s(cr.refundStatus) + "|" + s(cr.timestamp) + "|" + s(cr.reason));
            }
        } catch (IOException ignored) {}
    }

    // ═══════════════════════════════════════════════════════════════════
    //  WHATSAPP DELIVERIES
    // ═══════════════════════════════════════════════════════════════════

    public synchronized List<WhatsAppDelivery> loadDeliveries() {
        List<WhatsAppDelivery> list = new ArrayList<>();
        File f = new File(DELIVERIES_FILE);
        if (!f.exists()) return list;
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] p = line.split("\\|", -1);
                if (p.length < 7) continue;
                WhatsAppDelivery d = new WhatsAppDelivery();
                d.deliveryId   = p[0];
                d.bookingId    = p[1];
                d.phone        = p[2];
                d.status       = p[3];
                d.attemptCount = parseInt(p[4], 0);
                d.lastAttempt  = p[5];
                d.notes        = p[6];
                list.add(d);
            }
        } catch (IOException ignored) {}
        return list;
    }

    public synchronized void saveDeliveries(List<WhatsAppDelivery> deliveries) {
        try (PrintWriter w = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(DELIVERIES_FILE, false), StandardCharsets.UTF_8))) {
            for (WhatsAppDelivery d : deliveries) {
                w.println(s(d.deliveryId) + "|" + s(d.bookingId) + "|" + s(d.phone) + "|"
                        + s(d.status) + "|" + d.attemptCount + "|"
                        + s(d.lastAttempt) + "|" + s(d.notes));
            }
        } catch (IOException ignored) {}
    }

    // ═══════════════════════════════════════════════════════════════════
    //  ROUTE REQUESTS
    // ═══════════════════════════════════════════════════════════════════

    public synchronized List<RouteRequest> loadRouteRequests() {
        List<RouteRequest> list = new ArrayList<>();
        File f = new File(ROUTE_REQ_FILE);
        if (!f.exists()) return list;
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] p = line.split("\\|", -1);
                if (p.length < 8) continue;
                RouteRequest rr = new RouteRequest();
                rr.requestId     = p[0];
                rr.username      = p[1];
                rr.source        = p[2];
                rr.destination   = p[3];
                rr.preferredTime = p[4];
                rr.notes         = p[5];
                rr.status        = p[6];
                rr.timestamp     = p[7];
                rr.adminReply    = p.length > 8 ? p[8] : "";
                list.add(rr);
            }
        } catch (IOException ignored) {}
        return list;
    }

    public synchronized void saveRouteRequests(List<RouteRequest> requests) {
        try (PrintWriter w = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(ROUTE_REQ_FILE, false), StandardCharsets.UTF_8))) {
            for (RouteRequest rr : requests) {
                w.println(s(rr.requestId) + "|" + s(rr.username) + "|" + s(rr.source) + "|"
                        + s(rr.destination) + "|" + s(rr.preferredTime) + "|"
                        + s(rr.notes) + "|" + s(rr.status) + "|"
                        + s(rr.timestamp) + "|" + s(rr.adminReply));
            }
        } catch (IOException ignored) {}
    }

    // ═══════════════════════════════════════════════════════════════════
    //  Private Helpers
    // ═══════════════════════════════════════════════════════════════════

    /** Strip delimiter characters from a field value. */
    private String s(String input) {
        if (input == null) return "";
        return input.replace("|", "").replace("\n", "").replace("\r", "");
    }

    private int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private long parseLong(String s, long def) {
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return def; }
    }

    private double parseDouble(String s, double def) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return def; }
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
            String name = p.name == null ? "" : p.name.replace("|","").replace(":","").replace(";","");
            sb.append(name).append(":").append(p.age).append(":").append(p.gender);
        }
        return sb.toString();
    }
}
