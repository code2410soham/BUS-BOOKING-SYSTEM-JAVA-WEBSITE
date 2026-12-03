package com.aeroline.controller;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.RouteRequest;
import com.aeroline.service.AuditService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Random;

@RestController
@RequestMapping("/api/route-requests")
public class RouteRequestController {

    private final DataStore dataStore;
    private final AuditService auditService;
    private static final Random RANDOM = new Random();

    public RouteRequestController(DataStore dataStore, AuditService auditService) {
        this.dataStore = dataStore;
        this.auditService = auditService;
    }

    @PostMapping
    public ResponseEntity<?> submit(@RequestBody RouteRequestDto req, Authentication auth) {
        if (req.source() == null || req.source().isBlank()
                || req.destination() == null || req.destination().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Source and destination are required."));
        }
        String reqId = "RRQ-" + (10000 + RANDOM.nextInt(90000));
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        RouteRequest rr = new RouteRequest(reqId, auth.getName(),
                req.source().trim(), req.destination().trim(),
                req.preferredTime() != null ? req.preferredTime().trim() : "",
                req.notes() != null ? req.notes().trim() : "",
                "PENDING", timestamp, "");

        List<RouteRequest> requests = dataStore.loadRouteRequests();
        requests.add(rr);
        dataStore.saveRouteRequests(requests);
        auditService.log(auth.getName(), "CUSTOMER", "ROUTE_REQUEST_SUBMITTED",
                reqId + " (" + rr.source + " -> " + rr.destination + ")");

        return ResponseEntity.status(201).body(Map.of(
                "requestId", reqId,
                "message",   "Route request submitted successfully."
        ));
    }

    @GetMapping("/my")
    public ResponseEntity<?> myRequests(Authentication auth) {
        return ResponseEntity.ok(dataStore.loadRouteRequests().stream()
                .filter(rr -> rr.username.equalsIgnoreCase(auth.getName()))
                .toList());
    }

    @GetMapping
    public ResponseEntity<?> allRequests() {
        return ResponseEntity.ok(dataStore.loadRouteRequests());
    }

    public record RouteRequestDto(String source, String destination, String preferredTime, String notes) {}
}
