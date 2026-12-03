package com.aeroline.service;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.Bus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class BusService {

    private final DataStore dataStore;
    private static final Random RANDOM = new Random();

    public BusService(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    /**
     * Case-insensitive fuzzy/substring search across source, destination,
     * intermediate stops, busName, and busType, optionally filtered by operational date.
     */
    public List<Bus> search(String from, String to, String date) {
        String fl = from != null ? from.trim().toLowerCase() : "";
        String tl = to   != null ? to.trim().toLowerCase()   : "";

        String dayOfWeek = "";
        if (date != null && !date.isBlank()) {
            try { dayOfWeek = LocalDate.parse(date).getDayOfWeek().name(); }
            catch (Exception ignored) {}
        }
        final String targetDay = dayOfWeek;
        final String targetDate = date != null ? date.trim() : "";

        return dataStore.loadBuses().stream()
                .filter(Bus::isActive)
                .filter(b -> matchesFrom(b, fl) && matchesTo(b, tl))
                .filter(b -> matchesOperationalDate(b, targetDate, targetDay))
                .sorted(Comparator.comparing(b -> b.depTime))
                .collect(Collectors.toList());
    }

    public List<Bus> search(String from, String to) {
        return search(from, to, null);
    }

    private boolean matchesFrom(Bus b, String q) {
        if (q.isEmpty()) return true;
        return b.source.toLowerCase().contains(q)
                || b.busName.toLowerCase().contains(q)
                || (b.stops != null && b.stops.toLowerCase().contains(q));
    }

    private boolean matchesTo(Bus b, String q) {
        if (q.isEmpty()) return true;
        return b.destination.toLowerCase().contains(q)
                || (b.stops != null && b.stops.toLowerCase().contains(q));
    }

    private boolean matchesOperationalDate(Bus b, String date, String dayOfWeek) {
        if (b.operationalDays == null || b.operationalDays.isBlank() || date.isEmpty()) return true;
        String ops = b.operationalDays.toUpperCase();
        if (ops.contains("DAILY") || ops.contains("ALL")) return true;
        if (!dayOfWeek.isEmpty() && ops.contains(dayOfWeek)) return true;
        return ops.contains(date);
    }

    public Optional<Bus> findById(String busId) {
        return dataStore.loadBuses().stream()
                .filter(b -> b.busId.equalsIgnoreCase(busId))
                .findFirst();
    }

    public List<Bus> findAll() {
        return dataStore.loadBuses();
    }

    public List<String> getDistinctSources() {
        return dataStore.loadBuses().stream()
                .filter(Bus::isActive)
                .map(b -> b.source)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }

    public List<String> getDistinctDestinations() {
        return dataStore.loadBuses().stream()
                .filter(Bus::isActive)
                .map(b -> b.destination)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }

    public Bus create(String busName, String busType, String source, String destination,
                      String depTime, String arrTime, double fare, int totalSeats) {
        return create(busName, busType, source, destination, depTime, arrTime, fare, totalSeats, "", "");
    }

    public Bus create(String busName, String busType, String source, String destination,
                      String depTime, String arrTime, double fare, int totalSeats,
                      String stops, String operationalDays) {
        List<Bus> buses = dataStore.loadBuses();
        String busId = generateBusId(buses);
        Bus bus = new Bus(busId, busName, busType, source, destination, depTime, arrTime, fare, totalSeats);
        bus.stops = stops != null ? stops : "";
        bus.operationalDays = operationalDays != null ? operationalDays : "";
        buses.add(bus);
        dataStore.saveBuses(buses);
        return bus;
    }

    public Optional<Bus> update(String busId, String busName, String busType, String source,
                                 String destination, String depTime, String arrTime,
                                 double fare, int totalSeats, String status,
                                 String stops, String operationalDays) {
        List<Bus> buses = dataStore.loadBuses();
        for (Bus b : buses) {
            if (b.busId.equalsIgnoreCase(busId)) {
                if (busName         != null) b.busName         = busName;
                if (busType         != null) b.busType         = busType;
                if (source          != null) b.source          = source;
                if (destination     != null) b.destination     = destination;
                if (depTime         != null) b.depTime         = depTime;
                if (arrTime         != null) b.arrTime         = arrTime;
                if (fare            >  0)    b.fare            = fare;
                if (totalSeats      >  0)    b.totalSeats      = totalSeats;
                if (status          != null) b.status          = status.toUpperCase();
                if (stops           != null) b.stops           = stops;
                if (operationalDays != null) b.operationalDays = operationalDays;
                dataStore.saveBuses(buses);
                return Optional.of(b);
            }
        }
        return Optional.empty();
    }

    public boolean delete(String busId) {
        List<Bus> buses = dataStore.loadBuses();
        boolean removed = buses.removeIf(b -> b.busId.equalsIgnoreCase(busId));
        if (removed) dataStore.saveBuses(buses);
        return removed;
    }

    private String generateBusId(List<Bus> buses) {
        Set<String> existing = buses.stream().map(b -> b.busId).collect(Collectors.toSet());
        String id;
        do {
            id = "BUS-" + (1000 + RANDOM.nextInt(9000));
        } while (existing.contains(id));
        return id;
    }
}
