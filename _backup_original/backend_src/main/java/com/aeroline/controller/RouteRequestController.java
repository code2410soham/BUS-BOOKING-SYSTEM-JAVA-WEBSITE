package com.aeroline.controller;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.RouteRequest;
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
    private static final Random RANDOM = new Random();

    public RouteRequestController(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    @PostMapping
    public ResponseEntity<?> submit(@RequestBody RouteRequestDto req, Authentication auth) {
        String reqId = "RRQ-" + (10000 + RANDOM.nextInt(90000));
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        RouteRequest rr = new RouteRequest(reqId, auth.getName(),
                req.source(), req.destination(), req.preferredTime(),
                req.notes(), "PENDING", timestamp, "");

        List<RouteRequest> requests = dataStore.loadRouteRequests();
        requests.add(rr);
        dataStore.saveRouteRequests(requests);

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

    public record RouteRequestDto(String source, String destination, String preferredTime, String notes) {}
}
