package com.aeroline;

import com.aeroline.datastore.DataStore;
import com.aeroline.datastore.OtpStore;
import com.aeroline.model.*;
import com.aeroline.security.AerolineSecurityManager;
import com.aeroline.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AerolineBackendTests {

    @TempDir
    Path tempDir;

    private DataStore dataStore;
    private UserService userService;
    private BookingService bookingService;
    private BusService busService;
    private TicketService ticketService;

    @BeforeEach
    void setUp() {
        String dataPath = tempDir.resolve("data").toString();
        String ticketsPath = tempDir.resolve("tickets").toString();
        dataStore = new DataStore(dataPath);
        userService = new UserService(dataStore);
        bookingService = new BookingService(dataStore);
        busService = new BusService(dataStore);
        ticketService = new TicketService(ticketsPath);

        busService.create("Test Express", "AC Seater", "Mumbai", "Pune", "08:00 AM", "12:00 PM", 500.0, 40);
    }

    @Test
    void securityManager_pbkdf2AndLegacyMigration() {
        String hash = AerolineSecurityManager.hashPassword("Secret@123");
        assertTrue(hash.startsWith("PBKDF2:"));
        assertTrue(AerolineSecurityManager.verifyPassword("Secret@123", hash));
        assertFalse(AerolineSecurityManager.verifyPassword("Wrong@123", hash));

        String legacy = AerolineSecurityManager.legacyHash("OldPass@1");
        assertTrue(AerolineSecurityManager.isLegacyHash(legacy));
        assertTrue(AerolineSecurityManager.verifyPassword("OldPass@1", legacy));
    }

    @Test
    void userService_registerAuthenticateAndLockout() {
        User u = userService.register("testuser", "Pass@1234", "Test User", "+919876543210", "t@example.com");
        assertNotNull(u);
        assertEquals("CUSTOMER", u.role);

        // Duplicate username rejected
        assertNull(userService.register("testuser", "Pass@1234", "Dup", "+919876543211", ""));

        // Auth success
        var ok = userService.authenticate("testuser", "Pass@1234");
        assertTrue(ok.success());

        // Lockout after 5 failed attempts
        for (int i = 0; i < AerolineSecurityManager.MAX_FAILED_ATTEMPTS; i++) {
            assertFalse(userService.authenticate("testuser", "WrongPass").success());
        }
        var locked = userService.authenticate("testuser", "Pass@1234");
        assertFalse(locked.success());
        assertTrue(locked.message().toLowerCase().contains("locked"));
    }

    @Test
    void bookingService_preventsDoubleBookingAndCalculatesGst() {
        Bus bus = busService.findAll().get(0);
        String futureDate = java.time.LocalDate.now().plusDays(5).toString();
        List<Passenger> pax = List.of(new Passenger("Alice", 25, 'F'), new Passenger("Bob", 28, 'M'));

        Booking bk = bookingService.createBooking("soham", bus.busId, futureDate, List.of(1, 2), pax, "UPI");
        assertNotNull(bk);
        assertTrue(TicketService.isPNRValid(bk.pnr));
        assertEquals(1050.0, bk.farePaid, 0.01); // 2 * 500 + 5% GST

        // Overlapping seat 2 must fail
        Booking conflict = bookingService.createBooking("other", bus.busId, futureDate, List.of(2, 3), pax, "CASH");
        assertNull(conflict);

        // Cancellation with 90% standard refund
        CancellationRecord cr = bookingService.cancelBooking(bk.bookingId, "soham", "CUSTOMER", "Plans changed");
        assertNotNull(cr);
        assertEquals(945.0, cr.refundAmount, 0.01);
    }

    @Test
    void ticketService_generatesHtmlTicket() {
        Bus bus = busService.findAll().get(0);
        User user = new User("soham", "hash", "Soham Bahirat", "+918055352323", "s@example.com", "CUSTOMER");
        String futureDate = java.time.LocalDate.now().plusDays(3).toString();
        Booking bk = bookingService.createBooking("soham", bus.busId, futureDate, List.of(5),
                List.of(new Passenger("Soham", 20, 'M')), "CARD");
        assertNotNull(bk);

        String path = ticketService.generateHtmlTicket(bk, bus, user);
        assertNotNull(path);
        assertTrue(new File(path).exists());
    }

    @Test
    void ticketService_generatesPdfTicket() {
        Bus bus = busService.findAll().get(0);
        User user = new User("soham", "hash", "Soham Bahirat", "+918055352323", "s@example.com", "CUSTOMER");
        String futureDate = java.time.LocalDate.now().plusDays(3).toString();
        Booking bk = bookingService.createBooking("soham", bus.busId, futureDate, List.of(6),
                List.of(new Passenger("Soham", 20, 'M')), "UPI");
        assertNotNull(bk);

        byte[] pdf = ticketService.generatePdfTicket(bk, bus, user);
        assertNotNull(pdf);
        assertTrue(pdf.length > 500);
        // Check PDF magic bytes (%PDF-)
        assertEquals('%', (char) pdf[0]);
        assertEquals('P', (char) pdf[1]);
        assertEquals('D', (char) pdf[2]);
        assertEquals('F', (char) pdf[3]);
        assertNotNull(ticketService.getPdfFile(bk.bookingId));
    }

    @Test
    void emailService_otpLifecycleAndRateLimit() {
        OtpStore otpStore = new OtpStore(tempDir.resolve("data").toString());

        // When SMTP is not configured, EmailService must NOT pretend emails were sent
        EmailService unconfigured = new EmailService(new JavaMailSenderImpl(), otpStore, ticketService, false, "", "noreply@aeroline.com", tempDir.resolve("data").toString());
        assertFalse(unconfigured.isSmtpConfigured());
        assertEquals(EmailService.OtpResult.NOT_CONFIGURED, unconfigured.sendForgotPasswordOtp("alice@example.com"));

        // With SMTP enabled and a stubbed mail sender (no network call)
        JavaMailSenderImpl stubSender = new JavaMailSenderImpl() {
            @Override
            public void send(jakarta.mail.internet.MimeMessage mimeMessage) { /* no-op stub */ }
        };
        EmailService configured = new EmailService(stubSender, otpStore, ticketService, true, "smtp@example.com", "noreply@aeroline.com", tempDir.resolve("data").toString());
        assertTrue(configured.isSmtpConfigured());
        assertEquals(EmailService.OtpResult.SENT, configured.sendForgotPasswordOtp("alice@example.com"));

        // Immediate resend within 2-min cooldown should be rate-limited
        assertEquals(EmailService.OtpResult.RATE_LIMITED, configured.sendForgotPasswordOtp("alice@example.com"));

        // Verify stored OTP record is hashed (not plain 6-digit)
        List<OtpRecord> records = otpStore.load();
        assertEquals(1, records.size());
        assertTrue(records.get(0).hashedOtp.startsWith("PBKDF2:"));

        // Wrong OTP fails, and 5th wrong attempt triggers MAX_ATTEMPTS
        for (int i = 0; i < 4; i++) {
            assertEquals(EmailService.VerifyResult.INVALID, configured.verifyOtp("alice@example.com", "000000"));
        }
        assertEquals(EmailService.VerifyResult.MAX_ATTEMPTS, configured.verifyOtp("alice@example.com", "000000"));
    }

    @Test
    void bookingService_tieredRefundsRescheduleAndLoyaltyStats() {
        assertEquals(90, BookingService.computeTieredRefundPercent(30.0, false));
        assertEquals(75, BookingService.computeTieredRefundPercent(18.0, false));
        assertEquals(50, BookingService.computeTieredRefundPercent(5.0, false));
        assertEquals(0, BookingService.computeTieredRefundPercent(1.0, false));

        Bus bus = busService.findAll().get(0);
        String d1 = java.time.LocalDate.now().plusDays(4).toString();
        String d2 = java.time.LocalDate.now().plusDays(6).toString();
        Booking bk = bookingService.createBooking("loyalty_user", bus.busId, d1, List.of(10),
                List.of(new Passenger("Tester", 24, 'M')), "UPI");
        assertNotNull(bk);
        assertEquals(10, bk.pnr.length());

        // Reschedule to d2, seat 11
        var resched = bookingService.rescheduleBooking(bk.bookingId, d2, List.of(11), "loyalty_user", "CUSTOMER");
        assertTrue(resched.success());
        assertEquals(d2, resched.booking().date);
        assertFalse(bookingService.getOccupiedSeats(bus.busId, d1).contains(10));
        assertTrue(bookingService.getOccupiedSeats(bus.busId, d2).contains(11));

        // Loyalty stats
        var stats = bookingService.getPassengerStats("loyalty_user");
        assertEquals(5, stats.get("loyaltyPoints")); // floor(525 / 100) = 5
        assertEquals("Bronze", stats.get("loyaltyTier"));
    }
}
