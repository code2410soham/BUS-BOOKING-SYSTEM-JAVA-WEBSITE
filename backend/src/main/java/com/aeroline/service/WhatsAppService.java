package com.aeroline.service;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * WhatsAppService – manages the persistent PostgreSQL queue of delivery tasks
 * for the local bridge agent (survives cloud restarts/sleeps).
 */
@Service
public class WhatsAppService {

    private final DataStore dataStore;
    private final JdbcTemplate jdbc;
    private static final Random RANDOM = new Random();
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    public WhatsAppService(DataStore dataStore, JdbcTemplate jdbc) {
        this.dataStore = dataStore;
        this.jdbc = jdbc;
    }

    // ── Queue a delivery task ──────────────────────────────────────────

    public synchronized WhatsAppDelivery queueDelivery(String bookingId, String phone,
                                           String message, boolean force) {
        List<WhatsAppDelivery> deliveries = dataStore.loadDeliveries();

        // Always avoid duplicating an already QUEUED task for the same booking
        for (WhatsAppDelivery d : deliveries) {
            if (d.bookingId.equalsIgnoreCase(bookingId) && "QUEUED".equals(d.status)) {
                return d;
            }
        }

        // Duplicate-send prevention when not forced
        if (!force) {
            for (WhatsAppDelivery d : deliveries) {
                if (d.bookingId.equalsIgnoreCase(bookingId) && "SENT".equals(d.status)) {
                    return d;
                }
            }
        }

        String timestamp = LocalDateTime.now().format(FMT);
        // On manual retry, reuse the latest existing record for this booking to avoid duplicate audit rows
        if (force) {
            Optional<WhatsAppDelivery> existing = deliveries.stream()
                    .filter(d -> d.bookingId.equalsIgnoreCase(bookingId))
                    .max(Comparator.comparing(d -> d.lastAttempt));
            if (existing.isPresent()) {
                WhatsAppDelivery d = existing.get();
                d.phone       = phone;
                d.status      = "QUEUED";
                d.lastAttempt = timestamp;
                d.notes       = "Manual retry queued by Admin";
                dataStore.saveDeliveries(deliveries);
                jdbc.update("UPDATE whatsapp_deliveries SET message_body=? WHERE delivery_id=?", message, d.deliveryId);
                return d;
            }
        }

        String deliveryId = "WAD-" + (10000 + RANDOM.nextInt(90000));
        WhatsAppDelivery record = new WhatsAppDelivery(
                deliveryId, bookingId, phone, "QUEUED", 0, timestamp,
                "Queued for local bridge agent");

        deliveries.add(record);
        dataStore.saveDeliveries(deliveries);
        jdbc.update("UPDATE whatsapp_deliveries SET message_body=? WHERE delivery_id=?", message, deliveryId);

        return record;
    }

    // ── Bridge agent poll (persistent PostgreSQL queue) ───────────────

    public synchronized Optional<PendingTask> pollTask() {
        List<PendingTask> rows = jdbc.query(
                "SELECT delivery_id, phone, message_body FROM whatsapp_deliveries WHERE status = 'QUEUED' ORDER BY last_attempt ASC, delivery_id ASC LIMIT 1",
                (rs, rowNum) -> new PendingTask(
                        rs.getString("delivery_id"),
                        rs.getString("phone"),
                        rs.getString("message_body")
                ));
        if (rows.isEmpty()) return Optional.empty();
        PendingTask task = rows.get(0);
        jdbc.update("UPDATE whatsapp_deliveries SET status = 'DISPATCHED' WHERE delivery_id = ?", task.deliveryId());
        return Optional.of(task);
    }

    // ── Bridge agent ACK (called after automation completes) ─────────

    public boolean acknowledgeDelivery(String deliveryId, String status, String notes) {
        List<WhatsAppDelivery> deliveries = dataStore.loadDeliveries();
        for (WhatsAppDelivery d : deliveries) {
            if (d.deliveryId.equalsIgnoreCase(deliveryId)) {
                d.status       = status; // SENT | FAILED | UNKNOWN
                d.attemptCount = d.attemptCount + 1;
                d.lastAttempt  = LocalDateTime.now().format(FMT);
                d.notes        = notes != null ? notes : d.notes;
                dataStore.saveDeliveries(deliveries);
                return true;
            }
        }
        return false;
    }

    // ── Status queries ─────────────────────────────────────────────────

    public Optional<WhatsAppDelivery> getDeliveryByBookingId(String bookingId) {
        return dataStore.loadDeliveries().stream()
                .filter(d -> d.bookingId.equalsIgnoreCase(bookingId))
                .max(Comparator.comparing(d -> d.lastAttempt));
    }

    public List<WhatsAppDelivery> getAllDeliveries() {
        return dataStore.loadDeliveries().stream()
                .sorted(Comparator.comparing((WhatsAppDelivery d) -> d.lastAttempt).reversed())
                .collect(Collectors.toList());
    }

    // ── Build WhatsApp message (preserved from original WhatsAppService) ──

    public static String buildConfirmationMessage(User user, Booking booking, Bus bus) {
        StringBuilder msg = new StringBuilder();
        String dayName = "";
        try {
            dayName = " (" + java.time.LocalDate.parse(booking.date).getDayOfWeek().name() + ")";
        } catch (Exception ignored) {}

        msg.append("*Aeroline Travels - Booking Confirmed*\n\n")
           .append("Dear ").append(user.fullName).append(",\n")
           .append("Your ticket has been confirmed. Details:\n")
           .append("• *PNR:* ").append(booking.pnr).append("\n")
           .append("• *Booking ID:* ").append(booking.bookingId).append("\n")
           .append("• *Bus:* ").append(bus.busName).append(" (").append(bus.busType).append(")\n")
           .append("• *Route:* ").append(bus.source).append(" -> ").append(bus.destination).append("\n")
           .append("• *Date:* ").append(booking.date).append(dayName)
           .append(" (").append(bus.depTime).append(")\n")
           .append("• *Seats:* ");

        for (int i = 0; i < booking.seatNumbers.size(); i++) {
            msg.append(booking.seatNumbers.get(i));
            if (i + 1 < booking.seatNumbers.size()) msg.append(", ");
        }

        msg.append("\n• *Total Fare:* Rs. ")
           .append(String.format(Locale.US, "%.2f", booking.farePaid)).append("\n")
           .append("• *Payment Status:* ").append(booking.paymentStatus).append("\n\n")
           .append("Thank you for choosing Aeroline Travels! Safe journey!");

        return msg.toString();
    }

    public record PendingTask(String deliveryId, String phone, String message) {}
}
