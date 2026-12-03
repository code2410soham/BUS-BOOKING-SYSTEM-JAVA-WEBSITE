package com.aeroline.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * TemporalService — full TRBAC (Day, Date & Time Authorization) restored from
 * original TemporalAuthorizationService.java:
 *  - Operator shift hours (06:00 - 23:00) on configured working days
 *  - Max advance booking window (60 days)
 *  - Booking cutoff (30 minutes before departure)
 *  - Cancellation cutoff (2 hours before departure)
 *  - Reschedule / schedule-modification cutoff (4 hours before departure)
 *  - Admin emergency 24x7 override toggle
 */
@Service
public class TemporalService {

    private static JdbcTemplate jdbcTemplate;

    private static int operatorStartHour     = 6;
    private static int operatorStartMinute   = 0;
    private static int operatorEndHour       = 23;
    private static int operatorEndMinute     = 0;
    private static Set<DayOfWeek> operatorAllowedDays = new LinkedHashSet<>(Arrays.asList(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));

    private static int maxAdvanceBookingDays   = 60;
    private static int bookingCutoffMinutes    = 30;
    private static int cancellationCutoffHours = 2;
    private static int rescheduleCutoffHours   = 4;
    private static boolean emergencyOverride24x7 = false;

    @Autowired
    public TemporalService(JdbcTemplate jdbc) {
        jdbcTemplate = jdbc;
        loadConfig();
    }

    public record CutoffResult(boolean allowed, String reason) {}

    // ── Config Persistence (PostgreSQL temporal_policy table) ──────────

    public static synchronized void loadConfig() {
        if (jdbcTemplate == null) return;
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT * FROM temporal_policy WHERE id = 1");
            if (rows.isEmpty()) {
                saveConfig();
                return;
            }
            Map<String, Object> r = rows.get(0);
            operatorStartHour       = ((Number) r.get("operator_start_hour")).intValue();
            operatorStartMinute     = ((Number) r.get("operator_start_minute")).intValue();
            operatorEndHour         = ((Number) r.get("operator_end_hour")).intValue();
            operatorEndMinute       = ((Number) r.get("operator_end_minute")).intValue();
            String daysStr          = String.valueOf(r.get("operator_allowed_days"));
            Set<DayOfWeek> days = new LinkedHashSet<>();
            for (String d : daysStr.split(",")) {
                try { days.add(DayOfWeek.valueOf(d.trim().toUpperCase())); } catch (Exception ignored) {}
            }
            if (!days.isEmpty()) operatorAllowedDays = days;
            maxAdvanceBookingDays   = ((Number) r.get("max_advance_booking_days")).intValue();
            bookingCutoffMinutes    = ((Number) r.get("booking_cutoff_minutes")).intValue();
            cancellationCutoffHours = ((Number) r.get("cancellation_cutoff_hours")).intValue();
            rescheduleCutoffHours   = ((Number) r.get("reschedule_cutoff_hours")).intValue();
            emergencyOverride24x7   = Boolean.TRUE.equals(r.get("emergency_override_24x7"));
        } catch (Exception ignored) {}
    }

    public static synchronized void saveConfig() {
        if (jdbcTemplate == null) return;
        StringBuilder sb = new StringBuilder();
        for (DayOfWeek d : operatorAllowedDays) {
            if (sb.length() > 0) sb.append(",");
            sb.append(d.name());
        }
        String daysStr = sb.toString();
        try {
            int updated = jdbcTemplate.update(
                    "UPDATE temporal_policy SET operator_start_hour=?, operator_start_minute=?, operator_end_hour=?, operator_end_minute=?, operator_allowed_days=?, max_advance_booking_days=?, booking_cutoff_minutes=?, cancellation_cutoff_hours=?, reschedule_cutoff_hours=?, emergency_override_24x7=? WHERE id=1",
                    operatorStartHour, operatorStartMinute, operatorEndHour, operatorEndMinute,
                    daysStr, maxAdvanceBookingDays, bookingCutoffMinutes,
                    cancellationCutoffHours, rescheduleCutoffHours, emergencyOverride24x7);
            if (updated == 0) {
                jdbcTemplate.update(
                        "INSERT INTO temporal_policy (id, operator_start_hour, operator_start_minute, operator_end_hour, operator_end_minute, operator_allowed_days, max_advance_booking_days, booking_cutoff_minutes, cancellation_cutoff_hours, reschedule_cutoff_hours, emergency_override_24x7) VALUES (1,?,?,?,?,?,?,?,?,?,?)",
                        operatorStartHour, operatorStartMinute, operatorEndHour, operatorEndMinute,
                        daysStr, maxAdvanceBookingDays, bookingCutoffMinutes,
                        cancellationCutoffHours, rescheduleCutoffHours, emergencyOverride24x7);
            }
        } catch (Exception ignored) {}
    }

    public static synchronized Map<String, Object> getPolicySnapshot() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("operatorStartHour", operatorStartHour);
        map.put("operatorStartMinute", operatorStartMinute);
        map.put("operatorEndHour", operatorEndHour);
        map.put("operatorEndMinute", operatorEndMinute);
        map.put("operatorAllowedDays", operatorAllowedDays.stream().map(Enum::name).toList());
        map.put("maxAdvanceBookingDays", maxAdvanceBookingDays);
        map.put("bookingCutoffMinutes", bookingCutoffMinutes);
        map.put("cancellationCutoffHours", cancellationCutoffHours);
        map.put("rescheduleCutoffHours", rescheduleCutoffHours);
        map.put("emergencyOverride24x7", emergencyOverride24x7);
        map.put("operatorWindowActive", isRoleAuthorizedNow("OPERATOR").allowed());
        map.put("serverTime", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        return map;
    }

    public static synchronized void updatePolicy(
            Integer opStartH, Integer opStartM, Integer opEndH, Integer opEndM,
            List<String> allowedDays, Integer maxAdvDays, Integer bookCutoffMin,
            Integer cancelCutoffHrs, Integer reschedCutoffHrs, Boolean override24x7) {
        if (opStartH != null && opStartH >= 0 && opStartH <= 23) operatorStartHour = opStartH;
        if (opStartM != null && opStartM >= 0 && opStartM <= 59) operatorStartMinute = opStartM;
        if (opEndH != null && opEndH >= 0 && opEndH <= 23) operatorEndHour = opEndH;
        if (opEndM != null && opEndM >= 0 && opEndM <= 59) operatorEndMinute = opEndM;
        if (allowedDays != null && !allowedDays.isEmpty()) {
            Set<DayOfWeek> days = new LinkedHashSet<>();
            for (String d : allowedDays) {
                try { days.add(DayOfWeek.valueOf(d.trim().toUpperCase())); } catch (Exception ignored) {}
            }
            if (!days.isEmpty()) operatorAllowedDays = days;
        }
        if (maxAdvDays != null && maxAdvDays >= 1 && maxAdvDays <= 365) maxAdvanceBookingDays = maxAdvDays;
        if (bookCutoffMin != null && bookCutoffMin >= 0 && bookCutoffMin <= 240) bookingCutoffMinutes = bookCutoffMin;
        if (cancelCutoffHrs != null && cancelCutoffHrs >= 0 && cancelCutoffHrs <= 72) cancellationCutoffHours = cancelCutoffHrs;
        if (reschedCutoffHrs != null && reschedCutoffHrs >= 0 && reschedCutoffHrs <= 72) rescheduleCutoffHours = reschedCutoffHrs;
        if (override24x7 != null) emergencyOverride24x7 = override24x7;
        saveConfig();
    }

    // ── 1. Role Operational Window ─────────────────────────────────────

    public static CutoffResult isRoleAuthorizedNow(String role) {
        if (emergencyOverride24x7) return new CutoffResult(true, "");
        if ("ADMIN".equalsIgnoreCase(role) || "CUSTOMER".equalsIgnoreCase(role)) {
            return new CutoffResult(true, "");
        }
        if ("OPERATOR".equalsIgnoreCase(role)) {
            LocalDateTime now = LocalDateTime.now();
            DayOfWeek day = now.getDayOfWeek();
            if (!operatorAllowedDays.contains(day)) {
                return new CutoffResult(false, "Booking Operator counter is closed on " + day + ".");
            }
            LocalTime t = now.toLocalTime();
            LocalTime start = LocalTime.of(operatorStartHour, operatorStartMinute);
            LocalTime end = LocalTime.of(operatorEndHour, operatorEndMinute);
            if (t.isBefore(start) || t.isAfter(end)) {
                return new CutoffResult(false, String.format(
                        "Booking Operator access is restricted to %02d:%02d–%02d:%02d. Current time: %02d:%02d.",
                        operatorStartHour, operatorStartMinute, operatorEndHour, operatorEndMinute,
                        t.getHour(), t.getMinute()));
            }
            return new CutoffResult(true, "");
        }
        return new CutoffResult(false, "Unknown role.");
    }

    // ── 2. Advance Booking Date Authorization ──────────────────────────

    public static CutoffResult isDateAuthorizedForBooking(String date) {
        try {
            LocalDate target = LocalDate.parse(date);
            LocalDate today = LocalDate.now();
            if (target.isBefore(today)) {
                return new CutoffResult(false, "Journey date cannot be in the past.");
            }
            LocalDate maxDate = today.plusDays(maxAdvanceBookingDays);
            if (target.isAfter(maxDate)) {
                return new CutoffResult(false, "Advance booking is allowed up to "
                        + maxAdvanceBookingDays + " days in advance (Max date: " + maxDate + ").");
            }
            return new CutoffResult(true, "");
        } catch (Exception e) {
            return new CutoffResult(false, "Invalid journey date format. Expected YYYY-MM-DD.");
        }
    }

    // ── 3. Booking Cutoff (30 min before departure) ────────────────────

    public static CutoffResult isBookingAllowed(String date, String depTime) {
        CutoffResult dateCheck = isDateAuthorizedForBooking(date);
        if (!dateCheck.allowed()) return dateCheck;
        try {
            LocalDate journeyDate = LocalDate.parse(date);
            LocalTime dep = parseTime(depTime);
            LocalDateTime departure = LocalDateTime.of(journeyDate, dep);
            long minutesUntilDep = ChronoUnit.MINUTES.between(LocalDateTime.now(), departure);
            if (minutesUntilDep < 0) {
                return new CutoffResult(false, "This bus has already departed.");
            }
            if (minutesUntilDep < bookingCutoffMinutes) {
                return new CutoffResult(false,
                        "Bookings close " + bookingCutoffMinutes + " minutes before departure ("
                                + minutesUntilDep + " min remaining).");
            }
            return new CutoffResult(true, "");
        } catch (Exception e) {
            return new CutoffResult(true, "");
        }
    }

    // ── 4. Cancellation Cutoff (2 hours before departure) ──────────────

    public static CutoffResult isCancellationAllowed(String date, String depTime) {
        try {
            LocalDate journeyDate = LocalDate.parse(date);
            LocalTime dep = parseTime(depTime);
            LocalDateTime departure = LocalDateTime.of(journeyDate, dep);
            long minutesUntilDep = ChronoUnit.MINUTES.between(LocalDateTime.now(), departure);
            if (minutesUntilDep < 0) {
                return new CutoffResult(false, "Cannot cancel tickets after departure.");
            }
            if (minutesUntilDep < cancellationCutoffHours * 60L) {
                return new CutoffResult(false,
                        "Cancellations are prohibited within " + cancellationCutoffHours + " hours of departure.");
            }
            return new CutoffResult(true, "");
        } catch (Exception e) {
            return new CutoffResult(true, "");
        }
    }

    // ── 5. Reschedule / Schedule Modification Cutoff (4 hours) ─────────

    public static CutoffResult isRescheduleAllowed(String currentDate, String depTime, String newDate) {
        if (newDate != null && !newDate.isBlank()) {
            CutoffResult dateCheck = isDateAuthorizedForBooking(newDate);
            if (!dateCheck.allowed()) return dateCheck;
        }
        try {
            LocalDate journeyDate = LocalDate.parse(currentDate);
            LocalTime dep = parseTime(depTime);
            LocalDateTime departure = LocalDateTime.of(journeyDate, dep);
            long minutesUntilDep = ChronoUnit.MINUTES.between(LocalDateTime.now(), departure);
            if (minutesUntilDep < 0) {
                return new CutoffResult(false, "Cannot reschedule a journey that has already departed.");
            }
            if (minutesUntilDep < rescheduleCutoffHours * 60L) {
                return new CutoffResult(false,
                        "Rescheduling is prohibited within " + rescheduleCutoffHours + " hours of departure.");
            }
            return new CutoffResult(true, "");
        } catch (Exception e) {
            return new CutoffResult(true, "");
        }
    }

    // ── 6. Time Helpers (for tiered refunds & journey duration) ────────

    /** Returns hours remaining until departure (can be negative if past). */
    public static double getHoursUntilDeparture(String date, String depTime) {
        try {
            LocalDate journeyDate = LocalDate.parse(date);
            LocalTime dep = parseTime(depTime);
            LocalDateTime departure = LocalDateTime.of(journeyDate, dep);
            return ChronoUnit.MINUTES.between(LocalDateTime.now(), departure) / 60.0;
        } catch (Exception e) {
            return 48.0; // safe fallback when time unparseable
        }
    }

    public static String calculateDuration(String depTime, String arrTime) {
        try {
            LocalTime dep = parseTime(depTime);
            LocalTime arr = parseTime(arrTime);
            long mins = ChronoUnit.MINUTES.between(dep, arr);
            if (mins < 0) mins += 24 * 60; // overnight journey
            return (mins / 60) + "h " + (mins % 60) + "m";
        } catch (Exception e) {
            return "";
        }
    }

    public static LocalTime parseTime(String depTime) {
        String[] patterns = {"hh:mm a", "hh:mma", "HH:mm", "h:mm a", "h:mma", "HHmm", "hhmm a", "hhmma"};
        String norm = depTime.trim().toUpperCase().replace(".", "");
        // Handle "1000 AM" -> "10:00 AM"
        if (norm.matches("^\\d{4}\\s*(AM|PM)$")) {
            norm = norm.substring(0, 2) + ":" + norm.substring(2).trim();
        }
        for (String pattern : patterns) {
            try {
                return LocalTime.parse(norm, DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
            } catch (DateTimeParseException ignored) {}
        }
        return LocalTime.parse(norm.replace(" ", ""),
                DateTimeFormatter.ofPattern("hh:mma", Locale.ENGLISH));
    }
}
