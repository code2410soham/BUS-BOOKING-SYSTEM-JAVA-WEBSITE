package com.aeroline.controller;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.*;
import com.aeroline.service.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/whatsapp")
public class WhatsAppController {

    private final WhatsAppService whatsAppService;
    private final BookingService  bookingService;
    private final BusService      busService;
    private final UserService     userService;
    private final AuditService    auditService;
    private final String          bridgeSecret;

    public WhatsAppController(WhatsAppService whatsAppService, BookingService bookingService,
                               BusService busService, UserService userService,
                               AuditService auditService,
                               @Value("${aeroline.bridge.secret}") String bridgeSecret) {
        this.whatsAppService = whatsAppService;
        this.bookingService  = bookingService;
        this.busService      = busService;
        this.userService     = userService;
        this.auditService    = auditService;
        this.bridgeSecret    = bridgeSecret;
    }

    // POST /api/whatsapp/send – queue a delivery for the bridge agent
    @PostMapping("/send")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ResponseEntity<?> sendTicket(@RequestBody SendRequest req, Authentication auth) {
        return bookingService.getBookingById(req.bookingId()).map(bk -> {
            User user = userService.findByUsername(bk.username).orElse(null);
            Bus  bus  = busService.findById(bk.busId).orElse(null);

            if (user == null || bus == null) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Booking user or bus not found."));
            }

            String phone = (req.phone() != null && !req.phone().isEmpty())
                    ? req.phone() : user.phone;
            String message = WhatsAppService.buildConfirmationMessage(user, bk, bus);

            WhatsAppDelivery delivery = whatsAppService.queueDelivery(
                    req.bookingId(), phone, message, req.force());

            String actor = auth != null ? auth.getName() : "staff";
            String role = auth != null ? auth.getAuthorities().stream()
                    .map(a -> a.getAuthority().replace("ROLE_", "")).findFirst().orElse("STAFF") : "STAFF";
            auditService.log(actor, role, "WHATSAPP_QUEUED",
                    delivery.deliveryId + " Booking=" + bk.bookingId + " Force=" + req.force());

            return ResponseEntity.ok(delivery);
        }).orElse(ResponseEntity.notFound().build());
    }

    // GET /api/whatsapp/status/{bookingId}
    @GetMapping("/status/{bookingId}")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ResponseEntity<?> status(@PathVariable String bookingId) {
        return whatsAppService.getDeliveryByBookingId(bookingId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // GET /api/whatsapp/deliveries (admin/operator)
    @GetMapping("/deliveries")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ResponseEntity<?> allDeliveries() {
        return ResponseEntity.ok(whatsAppService.getAllDeliveries());
    }

    // ── Bridge Agent Endpoints (authenticated by bridge secret token) ──

    // GET /api/whatsapp/bridge/poll
    @GetMapping("/bridge/poll")
    public ResponseEntity<?> bridgePoll(@RequestHeader("X-Bridge-Secret") String secret) {
        if (!bridgeSecret.equals(secret)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid bridge secret."));
        }
        return whatsAppService.pollTask()
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    // POST /api/whatsapp/bridge/ack
    @PostMapping("/bridge/ack")
    public ResponseEntity<?> bridgeAck(@RequestHeader("X-Bridge-Secret") String secret,
                                        @RequestBody AckRequest req) {
        if (!bridgeSecret.equals(secret)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid bridge secret."));
        }
        boolean updated = whatsAppService.acknowledgeDelivery(req.deliveryId(), req.status(), req.notes());
        return updated
                ? ResponseEntity.ok(Map.of("message", "Delivery status updated."))
                : ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Delivery not found."));
    }

    public record SendRequest(String bookingId, String phone, boolean force) {}
    public record AckRequest(String deliveryId, String status, String notes) {}
}
