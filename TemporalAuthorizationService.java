import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * TemporalAuthorizationService — Comprehensive Day, Date & Time Authorization (TRBAC).
 *
 * Enforces temporal policies across the entire system:
 * 1. Role Operational Windows:
 *    - Operator: Allowed working days (e.g. MON-SAT) and operational shift hours (e.g. 06:00 - 23:00).
 *    - Administrator: 24/7 or maintenance windows (emergency override toggle).
 *    - Customer: 24/7 online access.
 * 2. Advance Booking Date Authorization:
 *    - Booking authorized only between Today and Max Advance Days (e.g., 60 days).
 * 3. Departure Cutoff Time Authorization:
 *    - New Bookings: Blocked if departure is within cutoff (default: 30 minutes) or in past.
 *    - Cancellations: Blocked if departure is within cutoff (default: 2 hours) or in past.
 *    - Rescheduling: Blocked if departure is within cutoff (default: 4 hours) or in past.
 * 4. Temporal Audit Logging & Live Clock Display.
 */
public class TemporalAuthorizationService {

    private static final String CONFIG_FILE = "temporal_config.properties";

    // Default policy values
    private static int operatorStartHour = 6;      // 06:00 AM
    private static int operatorStartMinute = 0;
    private static int operatorEndHour = 23;       // 11:00 PM
    private static int operatorEndMinute = 0;
    private static Set<DayOfWeek> operatorAllowedDays = new HashSet<>(
            Arrays.asList(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                          DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));

    private static int maxAdvanceBookingDays = 60;     // Max days in future
    private static int bookingCutoffMinutes = 30;      // Cutoff before departure for booking
    private static int cancellationCutoffHours = 2;    // Cutoff before departure for cancellation
    private static int rescheduleCutoffHours = 4;      // Cutoff before departure for rescheduling
    private static boolean emergencyOverride24x7 = false; // Admin emergency override

    static {
        loadConfig();
    }

    // ── Configuration Persistence ───────────────────────────────────────

    public static synchronized void loadConfig() {
        File file = new File(CONFIG_FILE);
        if (!file.exists()) {
            saveConfig();
            return;
        }

        Properties props = new Properties();
        try (InputStream in = new FileInputStream(file)) {
            props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            operatorStartHour = Integer.parseInt(props.getProperty("operator.start.hour", "6"));
            operatorStartMinute = Integer.parseInt(props.getProperty("operator.start.minute", "0"));
            operatorEndHour = Integer.parseInt(props.getProperty("operator.end.hour", "23"));
            operatorEndMinute = Integer.parseInt(props.getProperty("operator.end.minute", "0"));

            String daysStr = props.getProperty("operator.allowed.days", "MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY,SATURDAY,SUNDAY");
            Set<DayOfWeek> days = new HashSet<>();
            for (String d : daysStr.split(",")) {
                try {
                    days.add(DayOfWeek.valueOf(d.trim().toUpperCase()));
                } catch (Exception ignored) {}
            }
            if (!days.isEmpty()) operatorAllowedDays = days;

            maxAdvanceBookingDays = Integer.parseInt(props.getProperty("booking.advance.max.days", "60"));
            bookingCutoffMinutes = Integer.parseInt(props.getProperty("booking.cutoff.minutes", "30"));
            cancellationCutoffHours = Integer.parseInt(props.getProperty("cancellation.cutoff.hours", "2"));
            rescheduleCutoffHours = Integer.parseInt(props.getProperty("reschedule.cutoff.hours", "4"));
            emergencyOverride24x7 = Boolean.parseBoolean(props.getProperty("emergency.override.24x7", "false"));
        } catch (Exception e) {
            // Keep defaults
        }
    }

    public static synchronized void saveConfig() {
        Properties props = new Properties();
        props.setProperty("operator.start.hour", String.valueOf(operatorStartHour));
        props.setProperty("operator.start.minute", String.valueOf(operatorStartMinute));
        props.setProperty("operator.end.hour", String.valueOf(operatorEndHour));
        props.setProperty("operator.end.minute", String.valueOf(operatorEndMinute));

        StringBuilder sb = new StringBuilder();
        for (DayOfWeek d : operatorAllowedDays) {
            if (sb.length() > 0) sb.append(",");
            sb.append(d.name());
        }
        props.setProperty("operator.allowed.days", sb.toString());
        props.setProperty("booking.advance.max.days", String.valueOf(maxAdvanceBookingDays));
        props.setProperty("booking.cutoff.minutes", String.valueOf(bookingCutoffMinutes));
        props.setProperty("cancellation.cutoff.hours", String.valueOf(cancellationCutoffHours));
        props.setProperty("reschedule.cutoff.hours", String.valueOf(rescheduleCutoffHours));
        props.setProperty("emergency.override.24x7", String.valueOf(emergencyOverride24x7));

        try (OutputStream out = new FileOutputStream(CONFIG_FILE)) {
            props.store(new OutputStreamWriter(out, StandardCharsets.UTF_8), "Aeroline Travels - Temporal Access Control Configuration");
        } catch (IOException ignored) {}
    }

    // ── Live Clock & Time Formatters ────────────────────────────────────

    public static LocalDateTime now() {
        return LocalDateTime.now();
    }

    public static String getLiveDayName() {
        return now().getDayOfWeek().name();
    }

    public static String getLiveFormattedTimestamp() {
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("EEEE, yyyy-MM-dd | HH:mm:ss");
        return now().format(dtf);
    }

    public static String getLiveHeaderBanner() {
        return "  [" + Color.YELLOW + getLiveFormattedTimestamp() + Color.RESET
                + " | Shift: " + (isRoleAuthorizedNow("OPERATOR").isAuthorized ? Color.GREEN + "OPEN" : Color.RED + "RESTRICTED") + Color.RESET + "]";
    }

    // ── Authorization Result Container ──────────────────────────────────

    public static class AuthResult {
        public final boolean isAuthorized;
        public final String reason;
        public final String auditDetails;

        public AuthResult(boolean isAuthorized, String reason, String auditDetails) {
            this.isAuthorized = isAuthorized;
            this.reason = reason;
            this.auditDetails = auditDetails;
        }

        public static AuthResult grant(String detail) {
            return new AuthResult(true, "Authorized", detail);
        }

        public static AuthResult deny(String reason, String detail) {
            return new AuthResult(false, reason, detail);
        }
    }

    // ── 1. Role Operational Window Authorization ────────────────────────

    /**
     * Checks if a user role is authorized to perform operations at the current day and time.
     */
    public static AuthResult isRoleAuthorizedNow(String role) {
        if (emergencyOverride24x7) {
            return AuthResult.grant("Emergency 24x7 policy override is ACTIVE.");
        }

        LocalDateTime current = now();
        DayOfWeek currentDay = current.getDayOfWeek();
        LocalTime currentTime = current.toLocalTime();

        if ("ADMIN".equalsIgnoreCase(role)) {
            // Admins have 24/7 authorization
            return AuthResult.grant("Administrator access authorized 24/7 (Day: " + currentDay + ", Time: " + currentTime + ")");
        }

        if ("CUSTOMER".equalsIgnoreCase(role)) {
            // Customers have 24/7 web access for browsing and bookings
            return AuthResult.grant("Passenger self-service portal authorized 24/7 (Day: " + currentDay + ")");
        }

        if ("OPERATOR".equalsIgnoreCase(role)) {
            // Verify Operator Day
            if (!operatorAllowedDays.contains(currentDay)) {
                return AuthResult.deny("Operating Counter is CLOSED on " + currentDay + ". Counter operates on: " + operatorAllowedDays,
                        "Day: " + currentDay + " not in authorized operating days.");
            }

            // Verify Operator Shift Window
            LocalTime shiftStart = LocalTime.of(operatorStartHour, operatorStartMinute);
            LocalTime shiftEnd = LocalTime.of(operatorEndHour, operatorEndMinute);

            if (currentTime.isBefore(shiftStart) || currentTime.isAfter(shiftEnd)) {
                return AuthResult.deny("Booking Operator operations restricted outside shift hours ("
                        + formatTime(shiftStart) + " to " + formatTime(shiftEnd) + "). Current time: " + formatTime(currentTime),
                        "Time: " + currentTime + " is outside counter shift window.");
            }

            return AuthResult.grant("Operator shift active (Window: " + formatTime(shiftStart) + " - " + formatTime(shiftEnd) + ")");
        }

        return AuthResult.deny("Unknown role for temporal authorization: " + role, "Role: " + role);
    }

    // ── 2. Advance Booking Date Authorization ────────────────────────────

    /**
     * Validates if the selected journey date is within the authorized temporal booking horizon.
     */
    public static AuthResult isDateAuthorizedForBooking(String journeyDate) {
        if (journeyDate == null || !ValidationUtils.isValidDate(journeyDate)) {
            return AuthResult.deny("Invalid date format. Expected YYYY-MM-DD.", "Date: " + journeyDate);
        }

        LocalDate targetDate = LocalDate.parse(journeyDate);
        LocalDate today = LocalDate.now();

        if (targetDate.isBefore(today)) {
            return AuthResult.deny("Journey date cannot be in the past (Today is " + today + ").", "Past date: " + targetDate);
        }

        LocalDate maxAllowedDate = today.plusDays(maxAdvanceBookingDays);
        if (targetDate.isAfter(maxAllowedDate)) {
            return AuthResult.deny("Advance booking is only authorized up to " + maxAdvanceBookingDays
                    + " days in advance (Max date: " + maxAllowedDate + ").", "Exceeds advance window: " + targetDate);
        }

        return AuthResult.grant("Date " + journeyDate + " is within authorized booking horizon (Today to " + maxAllowedDate + ").");
    }

    // ── 3. Bus Departure Time Authorization for New Bookings ─────────────

    /**
     * Verifies that the bus departure has not already occurred and is outside the booking cutoff window.
     */
    public static AuthResult isBookingAuthorizedForBus(String journeyDate, String depTimeStr) {
        LocalDateTime departureDateTime = parseBusDateTime(journeyDate, depTimeStr);
        if (departureDateTime == null) {
            // If cannot parse departure time strictly, verify journey date is not in the past
            return isDateAuthorizedForBooking(journeyDate);
        }

        LocalDateTime current = now();

        if (current.isAfter(departureDateTime)) {
            return AuthResult.deny("Bus has already departed (Scheduled Departure: "
                    + departureDateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) + "). Booking is closed.",
                    "Departure was at " + departureDateTime + ", current is " + current);
        }

        // Check Cutoff (e.g., must book at least 30 mins before departure)
        LocalDateTime cutoffThreshold = departureDateTime.minusMinutes(bookingCutoffMinutes);
        if (current.isAfter(cutoffThreshold)) {
            long minutesLeft = Duration.between(current, departureDateTime).toMinutes();
            return AuthResult.deny("Booking is closed within " + bookingCutoffMinutes
                    + "-minute departure cutoff window (" + minutesLeft + " mins left before departure).",
                    "Cutoff threshold " + cutoffThreshold + " reached.");
        }

        return AuthResult.grant("Booking temporally authorized. Scheduled departure: " + departureDateTime);
    }

    // ── 4. Cancellation Cutoff Time Authorization ────────────────────────

    /**
     * Verifies if a booking cancellation request is within the allowable time window.
     */
    public static AuthResult isCancellationAuthorized(String journeyDate, String depTimeStr) {
        LocalDateTime departureDateTime = parseBusDateTime(journeyDate, depTimeStr);
        if (departureDateTime == null) {
            // Fallback: check journey date
            LocalDate target = LocalDate.parse(journeyDate);
            if (target.isBefore(LocalDate.now())) {
                return AuthResult.deny("Cannot cancel tickets for journeys that have already completed.", "Past journey date: " + journeyDate);
            }
            return AuthResult.grant("Cancellation date authorized.");
        }

        LocalDateTime current = now();
        if (current.isAfter(departureDateTime)) {
            return AuthResult.deny("Cannot cancel tickets! The bus has already departed ("
                    + departureDateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) + ").",
                    "Past departure timestamp: " + departureDateTime);
        }

        LocalDateTime cancellationDeadline = departureDateTime.minusHours(cancellationCutoffHours);
        if (current.isAfter(cancellationDeadline)) {
            long hoursRemaining = Duration.between(current, departureDateTime).toHours();
            long minsRemaining = Duration.between(current, departureDateTime).toMinutes() % 60;
            return AuthResult.deny("Cancellation window closed! Cancellations are authorized up to "
                    + cancellationCutoffHours + " hours before departure (Only "
                    + hoursRemaining + "h " + minsRemaining + "m remaining).",
                    "Deadline was: " + cancellationDeadline);
        }

        return AuthResult.grant("Cancellation authorized. Window remains open until " + cancellationDeadline);
    }

    // ── 5. Rescheduling Cutoff Time Authorization ────────────────────────

    /**
     * Verifies if a booking rescheduling request is within the allowable time window.
     */
    public static AuthResult isReschedulingAuthorized(String currentJourneyDate, String depTimeStr, String newJourneyDate) {
        // Check new date validity
        AuthResult dateAuth = isDateAuthorizedForBooking(newJourneyDate);
        if (!dateAuth.isAuthorized) {
            return dateAuth;
        }

        LocalDateTime departureDateTime = parseBusDateTime(currentJourneyDate, depTimeStr);
        if (departureDateTime != null) {
            LocalDateTime current = now();
            if (current.isAfter(departureDateTime)) {
                return AuthResult.deny("Cannot reschedule a trip that has already commenced or departed.", "Departed at: " + departureDateTime);
            }

            LocalDateTime rescheduleDeadline = departureDateTime.minusHours(rescheduleCutoffHours);
            if (current.isAfter(rescheduleDeadline)) {
                return AuthResult.deny("Rescheduling is authorized only up to " + rescheduleCutoffHours
                        + " hours before departure. Deadline passed at "
                        + rescheduleDeadline.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) + ".",
                        "Deadline was: " + rescheduleDeadline);
            }
        }

        return AuthResult.grant("Rescheduling authorized for new date " + newJourneyDate);
    }

    // ── Date/Time Parsing Utility ───────────────────────────────────────

    public static LocalDateTime parseBusDateTime(String dateStr, String timeStr) {
        if (dateStr == null || timeStr == null) return null;
        try {
            LocalDate date = LocalDate.parse(dateStr.trim());
            LocalTime time = parseTimeFlexible(timeStr.trim());
            return LocalDateTime.of(date, time);
        } catch (Exception e) {
            return null;
        }
    }

    public static LocalTime parseTimeFlexible(String timeStr) {
        String clean = timeStr.trim().toUpperCase();
        // Try common formats: "08:00 AM", "8:00 AM", "08:00AM", "14:30"
        String[] patterns = {"hh:mm a", "h:mm a", "hh:mma", "h:mma", "HH:mm", "H:mm"};
        for (String pattern : patterns) {
            try {
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH);
                return LocalTime.parse(clean, formatter);
            } catch (DateTimeParseException ignored) {}
        }
        // Fallback default
        return LocalTime.of(8, 0);
    }

    private static String formatTime(LocalTime time) {
        return time.format(DateTimeFormatter.ofPattern("hh:mm a"));
    }

    // ── Policy Getters & Setters for Admin Control ──────────────────────

    public static int getOperatorStartHour() { return operatorStartHour; }
    public static int getOperatorStartMinute() { return operatorStartMinute; }
    public static int getOperatorEndHour() { return operatorEndHour; }
    public static int getOperatorEndMinute() { return operatorEndMinute; }
    public static Set<DayOfWeek> getOperatorAllowedDays() { return Collections.unmodifiableSet(operatorAllowedDays); }
    public static int getMaxAdvanceBookingDays() { return maxAdvanceBookingDays; }
    public static int getBookingCutoffMinutes() { return bookingCutoffMinutes; }
    public static int getCancellationCutoffHours() { return cancellationCutoffHours; }
    public static int getRescheduleCutoffHours() { return rescheduleCutoffHours; }
    public static boolean isEmergencyOverride24x7() { return emergencyOverride24x7; }

    public static synchronized void updateOperatorShift(int startH, int startM, int endH, int endM) {
        operatorStartHour = startH;
        operatorStartMinute = startM;
        operatorEndHour = endH;
        operatorEndMinute = endM;
        saveConfig();
    }

    public static synchronized void setEmergencyOverride(boolean override) {
        emergencyOverride24x7 = override;
        saveConfig();
    }

    public static synchronized void updateAdvanceBookingDays(int days) {
        maxAdvanceBookingDays = days;
        saveConfig();
    }

    public static synchronized void updateCutoffs(int bookingMins, int cancelHours, int rescheduleHours) {
        bookingCutoffMinutes = bookingMins;
        cancellationCutoffHours = cancelHours;
        rescheduleCutoffHours = rescheduleHours;
        saveConfig();
    }

    // ── Admin Policy Display ────────────────────────────────────────────

    public static void printPolicySummary() {
        ConsoleUtils.printSectionHeader("TEMPORAL ACCESS CONTROL & AUTHORIZATION POLICY (TRBAC)");
        System.out.println(Color.WHITE + "  Current System Time        : " + Color.YELLOW + getLiveFormattedTimestamp() + Color.RESET);
        System.out.println(Color.WHITE + "  Emergency 24/7 Override    : " + (emergencyOverride24x7 ? Color.RED + "ENABLED (ALL RESTRICTIONS BYPASSED)" : Color.GREEN + "DISABLED (ENFORCING POLICIES)") + Color.RESET);
        System.out.println("  " + "─".repeat(60));
        System.out.println(Color.WHITE + "  [ROLE OPERATIONAL WINDOWS]" + Color.RESET);
        System.out.println("  • Administrator            : 24/7 Unrestricted");
        System.out.println("  • Passenger Web Portal     : 24/7 Unrestricted");
        System.out.printf ("  • Operator Working Shift   : %02d:%02d to %02d:%02d%n", operatorStartHour, operatorStartMinute, operatorEndHour, operatorEndMinute);
        System.out.println("  • Operator Active Days     : " + operatorAllowedDays);
        System.out.println("  " + "─".repeat(60));
        System.out.println(Color.WHITE + "  [OPERATION TIME-LOCK POLICIES]" + Color.RESET);
        System.out.println("  • Max Advance Booking Days : " + maxAdvanceBookingDays + " Days");
        System.out.println("  • Booking Cutoff Window    : " + bookingCutoffMinutes + " Minutes prior to bus departure");
        System.out.println("  • Cancellation Cutoff      : " + cancellationCutoffHours + " Hours prior to bus departure");
        System.out.println("  • Rescheduling Cutoff      : " + rescheduleCutoffHours + " Hours prior to bus departure");
        System.out.println("  " + "─".repeat(60));
    }
}
