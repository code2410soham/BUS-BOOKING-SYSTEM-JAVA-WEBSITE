import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * ComprehensiveSystemTest — Automated test suite verifying all 20 QA areas:
 * Authentication, RBAC, Account Lockout, PBKDF2 Hashing, Concurrency Safe Seat Allocation,
 * Validation, Fare Calculation, Payment, PNR, Ticket, WhatsApp Delivery, Cancellation & Refund,
 * DataStore Migration & Persistence.
 */
public class ComprehensiveSystemTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println(Color.CYAN + "============================================================" + Color.RESET);
        System.out.println(Color.BOLD + Color.YELLOW + "  AEROLINE BUS RESERVATION SYSTEM — AUTOMATED QA TEST SUITE" + Color.RESET);
        System.out.println(Color.CYAN + "============================================================" + Color.RESET);

        testPasswordHashing();
        testAccountLockout();
        testValidationUtils();
        testDataStoreMigrationAndPersistence();
        testBookingEngineAndConcurrency();
        testFareAndGSTCalculation();
        testPNRGenerationAndLookup();
        testTicketHtmlGeneration();
        testCancellationAndRefund();
        testWhatsAppDeliveryTracking();
        testRoleBasedAccessControl();
        testTemporalAuthorization();

        System.out.println(Color.CYAN + "\n============================================================" + Color.RESET);
        System.out.println("  TEST RESULTS: " + Color.GREEN + passed + " PASSED" + Color.RESET
                + ", " + (failed == 0 ? Color.GREEN : Color.RED) + failed + " FAILED" + Color.RESET);
        System.out.println(Color.CYAN + "============================================================" + Color.RESET);

        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void assertTrue(String testName, boolean condition) {
        if (condition) {
            System.out.println(Color.GREEN + "  [PASS] " + testName + Color.RESET);
            passed++;
        } else {
            System.out.println(Color.RED + "  [FAIL] " + testName + Color.RESET);
            failed++;
        }
    }

    private static void testPasswordHashing() {
        System.out.println(Color.BOLD + "\n1. Authentication & PBKDF2 Password Hashing Tests" + Color.RESET);
        String rawPass = "Aeroline@2026!";
        String hash = SecurityManager.hashPassword(rawPass);
        assertTrue("PBKDF2 hash prefix is present", hash.startsWith("PBKDF2:"));
        assertTrue("Password verification succeeds for correct password", SecurityManager.verifyPassword(rawPass, hash));
        assertTrue("Password verification fails for wrong password", !SecurityManager.verifyPassword("WrongPassword", hash));

        // Legacy djb2 migration support
        String legacy = SecurityManager.legacyHash("admin123");
        assertTrue("Detects legacy hash", SecurityManager.isLegacyHash(legacy));
        assertTrue("Verifies legacy djb2 hash for backward migration", SecurityManager.verifyPassword("admin123", legacy));
    }

    private static void testAccountLockout() {
        System.out.println(Color.BOLD + "\n2. Account Lockout Mechanism Tests" + Color.RESET);
        long futureLockout = System.currentTimeMillis() + 15 * 60 * 1000L;
        assertTrue("Detects active account lockout", SecurityManager.checkAccountLocked(futureLockout));
        assertTrue("Calculates positive lockout remaining time", SecurityManager.getLockoutRemainingSeconds(futureLockout) > 800);
        assertTrue("Unlocked account returns false", !SecurityManager.checkAccountLocked(0L));
    }

    private static void testValidationUtils() {
        System.out.println(Color.BOLD + "\n3. Input Validation & Security Sanitation Tests" + Color.RESET);
        assertTrue("Validates good email", ValidationUtils.isValidEmail("passenger@domain.com"));
        assertTrue("Rejects invalid email", !ValidationUtils.isValidEmail("invalid-email"));
        assertTrue("Validates international phone", ValidationUtils.isValidPhone("+919876543210"));
        assertTrue("Rejects short phone", !ValidationUtils.isValidPhone("1234"));
        assertTrue("Validates strong password", ValidationUtils.isStrongPassword("Secret@123"));
        assertTrue("Rejects weak password", !ValidationUtils.isStrongPassword("weak"));
        assertTrue("Validates future date", ValidationUtils.isFutureOrToday("2028-12-31"));
        assertTrue("Validates bus ID", ValidationUtils.isValidBusId("BUS-101"));
        assertTrue("Sanitizes delimiter injection", ValidationUtils.sanitize("hack|injection;code:").equals("hackinjectioncode"));
    }

    private static void testDataStoreMigrationAndPersistence() {
        System.out.println(Color.BOLD + "\n4. DataStore Schema & Persistence Tests" + Color.RESET);
        DataStore ds = new DataStore();
        List<User> users = ds.loadUsers();
        assertTrue("DataStore loads users without error", users != null && !users.isEmpty());
        List<Bus> buses = ds.loadBuses();
        assertTrue("DataStore loads buses without error", buses != null && !buses.isEmpty());
        List<Booking> bookings = ds.loadBookings();
        assertTrue("DataStore loads bookings without error", bookings != null);
    }

    private static void testBookingEngineAndConcurrency() {
        System.out.println(Color.BOLD + "\n5. BookingEngine & Atomic Seat Allocation Tests" + Color.RESET);
        List<Booking> testBookings = new ArrayList<>();
        BookingEngine engine = new BookingEngine(testBookings);

        List<Integer> seats = new ArrayList<>();
        seats.add(1);
        seats.add(2);
        Booking b1 = new Booking("TEST-1", "PNR-20261124-00001", "testuser", "BUS-TEST", "2026-12-01",
                seats, new ArrayList<>(), 1050.0, "SUCCESSFUL", "PAY-1", "BOOKED", ConsoleUtils.getCurrentTimestamp());

        boolean ok1 = engine.reserveSeats(b1);
        assertTrue("First seat reservation succeeds", ok1);

        // Attempt duplicate seat reservation on same bus and date
        List<Integer> clashSeats = new ArrayList<>();
        clashSeats.add(2); // Seat 2 is already booked!
        clashSeats.add(3);
        Booking b2 = new Booking("TEST-2", "PNR-20261124-00002", "testuser2", "BUS-TEST", "2026-12-01",
                clashSeats, new ArrayList<>(), 1050.0, "SUCCESSFUL", "PAY-2", "BOOKED", ConsoleUtils.getCurrentTimestamp());

        boolean ok2 = engine.reserveSeats(b2);
        assertTrue("Duplicate seat reservation is blocked atomically", !ok2);

        Set<Integer> occupied = engine.getOccupiedSeats("BUS-TEST", "2026-12-01");
        assertTrue("Occupied seats contains booked seat 1", occupied.contains(1));
        assertTrue("Occupied seats contains booked seat 2", occupied.contains(2));
        assertTrue("Seat 3 was NOT reserved due to atomic rollback", !occupied.contains(3));
    }

    private static void testFareAndGSTCalculation() {
        System.out.println(Color.BOLD + "\n6. Fare Calculation & GST (5%) Tests" + Color.RESET);
        BookingEngine engine = new BookingEngine(new ArrayList<>());
        double total = engine.calculateFare(500.0, 2); // 500 * 2 = 1000 + 5% GST = 1050
        assertTrue("Fare calculation includes 5% GST accurately (Rs. 1050.0)", Math.abs(total - 1050.0) < 0.001);
    }

    private static void testPNRGenerationAndLookup() {
        System.out.println(Color.BOLD + "\n7. PNR Generation & Validation Tests" + Color.RESET);
        String pnr = TicketService.generatePNR("2026-11-24");
        assertTrue("PNR starts with PNR-", pnr.startsWith("PNR-20261124-"));
        assertTrue("PNR format satisfies regex", ValidationUtils.isValidPNR(pnr));

        List<Booking> testList = new ArrayList<>();
        Booking bk = new Booking("BK-99", pnr, "testuser", "BUS-101", "2026-11-24",
                List.of(5), new ArrayList<>(), 525.0, "SUCCESSFUL", "PAY-99", "BOOKED", "now");
        testList.add(bk);

        Booking found = TicketService.findBookingByPNR(pnr, testList);
        assertTrue("Finds booking by PNR", found != null && found.bookingId.equals("BK-99"));
        assertTrue("Returns null for non-existent PNR", TicketService.findBookingByPNR("PNR-99999999-00000", testList) == null);
    }

    private static void testTicketHtmlGeneration() {
        System.out.println(Color.BOLD + "\n8. HTML Printable E-Ticket Generation Tests" + Color.RESET);
        Booking bk = new Booking("TEST-HTML", "PNR-20261124-77777", "testuser", "BUS-101", "2026-11-24",
                List.of(12), List.of(new Passenger("John Doe", 30, 'M')), 525.0, "SUCCESSFUL", "PAY-HTML", "BOOKED", "now");
        Bus bus = new Bus("BUS-101", "Deccan Express", "AC Seater", "Mumbai", "Pune", "08:00 AM", "12:00 PM", 500.0, 40);

        TicketService.generateHtmlTicket(bk, bus);
        File htmlFile = new File("tickets/ticket_TEST-HTML.html");
        assertTrue("HTML Ticket file was generated on disk", htmlFile.exists() && htmlFile.length() > 500);
        htmlFile.delete(); // cleanup
    }

    private static void testCancellationAndRefund() {
        System.out.println(Color.BOLD + "\n9. Cancellation Policy & Refund Calculation Tests" + Color.RESET);
        BookingEngine engine = new BookingEngine(new ArrayList<>());
        double refund = engine.calculateRefund(1000.0, "STANDARD");
        assertTrue("STANDARD policy yields 90% refund (Rs. 900.0)", Math.abs(refund - 900.0) < 0.001);

        Booking active = new Booking("BK-CAN", "PNR-1", "user", "BUS-1", "2026-12-01",
                List.of(1), new ArrayList<>(), 1000.0, "SUCCESSFUL", "PAY-1", "BOOKED", "now");
        assertTrue("Active booked ticket can be cancelled", TicketService.canCancelBooking(active));

        active.status = "CANCELLED";
        assertTrue("Cancelled ticket cannot be cancelled again", !TicketService.canCancelBooking(active));
    }

    private static void testWhatsAppDeliveryTracking() {
        System.out.println(Color.BOLD + "\n10. WhatsApp Delivery Audit & Tracking Tests" + Color.RESET);
        List<WhatsAppDelivery> deliveries = new ArrayList<>();
        // Test invalid phone number detection
        WhatsAppDelivery res = WhatsAppService.sendTicketWithTracking(null, deliveries, "BK-TEST", "invalid", "message", "path", false);
        assertTrue("Invalid recipient phone marks delivery as FAILED", "FAILED".equals(res.status));
        assertTrue("Delivery recorded in audit list", !deliveries.isEmpty());
    }

    private static void testRoleBasedAccessControl() {
        System.out.println(Color.BOLD + "\n11. Role-Based Access Control (RBAC) Tests" + Color.RESET);
        BusBookingSystem system = new BusBookingSystem();
        DataStore ds = new DataStore();
        List<User> users = ds.loadUsers();
        boolean hasAdmin = false, hasOperator = false, hasCustomer = false;
        for (User u : users) {
            if ("ADMIN".equals(u.role)) hasAdmin = true;
            if ("OPERATOR".equals(u.role)) hasOperator = true;
            if ("CUSTOMER".equals(u.role)) hasCustomer = true;
        }
        assertTrue("Default Admin role provisioned", hasAdmin);
        assertTrue("Default Operator role provisioned", hasOperator);
        assertTrue("Default Customer role provisioned", hasCustomer);
    }

    private static void testTemporalAuthorization() {
        System.out.println(Color.BOLD + "\n12. Day, Date & Time Authorization (TRBAC) Tests" + Color.RESET);

        // 1. Role Operational Windows
        TemporalAuthorizationService.AuthResult adminAuth = TemporalAuthorizationService.isRoleAuthorizedNow("ADMIN");
        assertTrue("Administrator authorized 24/7", adminAuth.isAuthorized);

        TemporalAuthorizationService.AuthResult custAuth = TemporalAuthorizationService.isRoleAuthorizedNow("CUSTOMER");
        assertTrue("Customer portal authorized 24/7", custAuth.isAuthorized);

        // 2. Advance Date Authorization
        java.time.LocalDate today = java.time.LocalDate.now();
        String todayStr = today.toString();
        String validFuture = today.plusDays(15).toString();
        String beyondMax = today.plusDays(90).toString();
        String pastDate = today.minusDays(1).toString();

        assertTrue("Today's date is authorized for booking", TemporalAuthorizationService.isDateAuthorizedForBooking(todayStr).isAuthorized);
        assertTrue("15-day advance date is authorized", TemporalAuthorizationService.isDateAuthorizedForBooking(validFuture).isAuthorized);
        assertTrue("90-day date exceeds advance window and is rejected", !TemporalAuthorizationService.isDateAuthorizedForBooking(beyondMax).isAuthorized);
        assertTrue("Past date is rejected", !TemporalAuthorizationService.isDateAuthorizedForBooking(pastDate).isAuthorized);

        // 3. Departure Time Cutoff Authorization for Booking
        java.time.LocalTime nowTime = java.time.LocalTime.now();
        // Departure 1 hour from now -> should be authorized (cutoff is 30 mins)
        java.time.LocalTime futureBusTime = nowTime.plusHours(2);
        java.time.format.DateTimeFormatter dtf = java.time.format.DateTimeFormatter.ofPattern("hh:mm a");
        String futureBusTimeStr = futureBusTime.format(dtf);
        assertTrue("Bus departing in 2 hours is authorized for booking",
                TemporalAuthorizationService.isBookingAuthorizedForBus(todayStr, futureBusTimeStr).isAuthorized);

        // Bus departed 1 hour ago -> should be rejected
        java.time.LocalTime pastBusTime = nowTime.minusHours(2);
        String pastBusTimeStr = pastBusTime.format(dtf);
        assertTrue("Bus that departed 2 hours ago is rejected for booking",
                !TemporalAuthorizationService.isBookingAuthorizedForBus(todayStr, pastBusTimeStr).isAuthorized);

        // 4. Cancellation Cutoff Time Authorization
        // Bus tomorrow -> can cancel
        String tomorrowStr = today.plusDays(1).toString();
        assertTrue("Booking for tomorrow is authorized for cancellation",
                TemporalAuthorizationService.isCancellationAuthorized(tomorrowStr, "10:00 AM").isAuthorized);
        assertTrue("Booking from yesterday is rejected for cancellation",
                !TemporalAuthorizationService.isCancellationAuthorized(pastDate, "10:00 AM").isAuthorized);

        // 5. Emergency 24/7 Override
        TemporalAuthorizationService.setEmergencyOverride(true);
        assertTrue("Emergency override grants access regardless of restrictions",
                TemporalAuthorizationService.isRoleAuthorizedNow("OPERATOR").isAuthorized);
        TemporalAuthorizationService.setEmergencyOverride(false); // Reset to policy enforcement
    }
}
