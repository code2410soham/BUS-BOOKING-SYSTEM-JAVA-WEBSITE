package com.aeroline.controller;

import com.aeroline.model.Bus;
import com.aeroline.service.BookingService;
import com.aeroline.service.BusService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/buses")
public class BusController {

    private final BusService busService;
    private final BookingService bookingService;

    public BusController(BusService busService, BookingService bookingService) {
        this.busService     = busService;
        this.bookingService = bookingService;
    }

    // GET /api/buses/search?from=&to=&date= (public)
    @GetMapping("/search")
    public ResponseEntity<?> search(@RequestParam(required = false) String from,
                                     @RequestParam(required = false) String to,
                                     @RequestParam(required = false) String date) {
        return ResponseEntity.ok(busService.search(from, to, date));
    }

    // GET /api/buses/cities (public – for autocomplete)
    @GetMapping("/cities")
    public ResponseEntity<?> cities() {
        return ResponseEntity.ok(Map.of(
                "sources",      busService.getDistinctSources(),
                "destinations", busService.getDistinctDestinations()
        ));
    }

    // GET /api/buses/{busId} (public)
    @GetMapping("/{busId}")
    public ResponseEntity<?> getOne(@PathVariable String busId) {
        return busService.findById(busId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // GET /api/buses/{busId}/seats?date= (public)
    @GetMapping("/{busId}/seats")
    public ResponseEntity<?> getSeats(@PathVariable String busId,
                                       @RequestParam String date) {
        return busService.findById(busId).map(bus -> {
            Set<Integer> occupied = bookingService.getOccupiedSeats(busId, date);
            return ResponseEntity.ok(Map.of(
                    "busId",      busId,
                    "totalSeats", bus.totalSeats,
                    "occupied",   occupied,
                    "date",       date
            ));
        }).orElse(ResponseEntity.notFound().build());
    }

    // GET /api/buses (admin/operator)
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ResponseEntity<?> getAll() {
        return ResponseEntity.ok(busService.findAll());
    }

    // POST /api/buses (admin)
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> create(@RequestBody CreateBusRequest req) {
        Bus bus = busService.create(req.busName(), req.busType(), req.source(), req.destination(),
                req.depTime(), req.arrTime(), req.fare(), req.totalSeats(),
                req.stops(), req.operationalDays());
        return ResponseEntity.status(201).body(bus);
    }

    // PUT /api/buses/{busId} (admin)
    @PutMapping("/{busId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> update(@PathVariable String busId,
                                     @RequestBody UpdateBusRequest req) {
        return busService.update(busId, req.busName(), req.busType(), req.source(), req.destination(),
                        req.depTime(), req.arrTime(), req.fare(), req.totalSeats(), req.status(),
                        req.stops(), req.operationalDays())
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // DELETE /api/buses/{busId} (admin)
    @DeleteMapping("/{busId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> delete(@PathVariable String busId) {
        return busService.delete(busId)
                ? ResponseEntity.ok(Map.of("message", "Bus deleted."))
                : ResponseEntity.notFound().build();
    }

    public record CreateBusRequest(String busName, String busType, String source, String destination,
                                    String depTime, String arrTime, double fare, int totalSeats,
                                    String stops, String operationalDays) {}
    public record UpdateBusRequest(String busName, String busType, String source, String destination,
                                    String depTime, String arrTime, double fare, int totalSeats, String status,
                                    String stops, String operationalDays) {}
}
