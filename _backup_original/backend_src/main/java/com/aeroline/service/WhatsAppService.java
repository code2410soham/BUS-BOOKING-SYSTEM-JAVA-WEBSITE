package com.aeroline.service;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.Collectors;

/**
 * WhatsAppService – manages the queue of pending delivery tasks for the local bridge agent.
 * The bridge agent polls /api/whatsapp/bridge/poll, executes the WhatsApp Desktop automation
 * on the operator's PC, and ACKs via /api/whatsapp/bridge/ack.
 *
 * This preserves the FREE WhatsApp Desktop workflow from the original system.
 */
@Service
public class WhatsAppService {

    private final DataStore dataStore;
    private static final Random RANDOM = new Random();
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // In-memory queue of tasks waiting for the local bridge agent
    private final Queue<PendingTask> pendingQueue = new ConcurrentLinkedQueue<>();

    public WhatsAppService(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    // ── Queue a delivery task ──────────────────────────────────────────

    public WhatsAppDelivery queueDelivery(String bookingId, String phone,
                                           String message, boolean force) {
        List<WhatsAppDelivery> deliveries = dataStore.loadDeliveries();

        // Duplicate-send prevention
        if (!force) {
            for (WhatsAppDelivery d : deliveries) {
                if (d.bookingId.equalsIgnoreCase(bookingId)
                        && ("SENT".equals(d.status) || "QUEUED".equals(d.status))) {
                    return d; // Already sent or queued
                }
            }
        }

        String deliveryId = "WAD-" + (10000 + RANDOM.nextInt(90000));
        String timestamp  = LocalDateTime.now().format(FMT);
        WhatsAppDelivery record = new WhatsAppDelivery(
                deliveryId, bookingId, phone, "QUEUED", 0, timestamp,
                "Queued for local bridge agent");

        deliveries.add(record);
        dataStore.saveDeliveries(deliveries);

        // Add to in-memory queue for the bridge agent to pick up
        pendingQueue.add(new PendingTask(deliveryId, phone, message));

        return record;
    }

    // ── Bridge agent poll (called by local agent every 3s) ────────────

    public Optional<PendingTask> pollTask() {
        return Optional.ofNullable(pendingQueue.poll());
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
