package com.aeroline;

import com.aeroline.datastore.OtpStore;
import com.aeroline.model.*;
import com.aeroline.security.JwtTokenProvider;
import com.aeroline.service.EmailService;
import com.aeroline.service.TicketService;
import com.aeroline.service.UserService;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class EmailAndProfileIntegrationTest {

    @TempDir
    static Path tempDir;

    @DynamicPropertySource
    static void overrideProps(DynamicPropertyRegistry registry) {
        registry.add("aeroline.data-dir", () -> tempDir.toAbsolutePath().toString());
        registry.add("aeroline.tickets-dir", () -> tempDir.resolve("tickets").toAbsolutePath().toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserService userService;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private OtpStore otpStore;

    @Autowired
    private TicketService ticketService;

    @Test
    void profilePermissionsAndEmailAuditSecurity() throws Exception {
        // Customer & Operator blocked from Admin SMTP audit endpoints
        mockMvc.perform(get("/api/admin/emails/status").with(user("soham").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/emails/deliveries").with(user("operator").roles("OPERATOR")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/emails/status").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false));

        // Profile update ignores role escalation attempts and updates permitted fields only
        mockMvc.perform(put("/api/auth/profile")
                        .with(user("soham").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Soham Verified\",\"phone\":\"+919900001111\",\"address\":\"Pune, MH\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.user.address").value("Pune, MH"))
                .andExpect(jsonPath("$.user.emailVerified").value(false));

        // Forgot password when SMTP is NOT configured never pretends sent -> 503
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"soham@example.com\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.smtpConfigured").value(false));

        // Single-use reset token enforcement
        String resetToken = jwtTokenProvider.generateResetToken("soham@example.com");
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resetToken\":\"" + resetToken + "\",\"newPassword\":\"NewPass@123\"}"))
                .andExpect(status().isOk());

        // Second use of same resetToken MUST fail (401)
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resetToken\":\"" + resetToken + "\",\"newPassword\":\"NewPass@456\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void centralizedEmailServiceHandlesVerifiedUnverifiedRetryAndFailure() {
        JavaMailSender sender = Mockito.mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));

        EmailService svc = new EmailService(
                sender, otpStore, ticketService,
                true, "sender@aeroline.com", "sender@aeroline.com", "Aeroline Travels",
                "http://localhost:5173", "support@aeroline.com", 10, 60, 5,
                tempDir.toAbsolutePath().toString()
        );

        Bus bus = new Bus("BUS-999", "SMTP Express", "AC Sleeper", "Pune", "Goa", "09:00 PM", "07:00 AM", 900.0, 36);
        Booking bk = new Booking("TXN-99901", "PNR-99901", "u_verified", "BUS-999", "2026-12-20",
                List.of(1, 2), List.of(new Passenger("Tester", 26, 'M')), 1800.0, "SUCCESSFUL", "PAY-1", "BOOKED", "2026-12-03 00:00:00");

        // 1. Unverified user -> SKIPPED_UNVERIFIED (never sent, logged clearly)
        User unverified = new User("u_unver", "hash", "Unverified User", "+919000000001", "unver@example.com", "CUSTOMER");
        unverified.emailVerified = false;
        assertFalse(svc.sendBookingConfirmation(unverified, bk, bus));
        verify(sender, never()).send(any(MimeMessage.class));

        // 2. Missing email -> SKIPPED_NO_EMAIL
        User noEmail = new User("u_noemail", "hash", "No Email User", "+919000000002", "", "CUSTOMER");
        assertFalse(svc.sendBookingConfirmation(noEmail, bk, bus));

        // 3. Verified user -> SENT with PDF attachment
        User verified = new User("u_verified", "hash", "Verified User", "+919000000003", "ver@example.com", "CUSTOMER");
        verified.emailVerified = true;
        assertTrue(svc.sendBookingConfirmation(verified, bk, bus));
        verify(sender, times(1)).send(any(MimeMessage.class));

        // 4. Transient SMTP failure -> retries once and succeeds on 2nd attempt
        doThrow(new MailSendException("Temporary network blip"))
                .doNothing()
                .when(sender).send(any(MimeMessage.class));
        assertTrue(svc.sendRescheduleConfirmation(verified, bk, bus));
        verify(sender, times(3)).send(any(MimeMessage.class));

        // 5. Persistent SMTP failure -> records FAILED (never pretends SENT)
        doThrow(new MailSendException("Auth rejected")).when(sender).send(any(MimeMessage.class));
        assertFalse(svc.sendTestEmail("fail@example.com"));

        List<EmailDelivery> logs = svc.getRecentDeliveries();
        assertTrue(logs.stream().anyMatch(l -> "SKIPPED_UNVERIFIED".equals(l.status)));
        assertTrue(logs.stream().anyMatch(l -> "SKIPPED_NO_EMAIL".equals(l.status)));
        assertTrue(logs.stream().anyMatch(l -> "SENT".equals(l.status) && "BOOKING_CONFIRMATION".equals(l.eventType)));
        assertTrue(logs.stream().anyMatch(l -> "FAILED".equals(l.status) && "SMTP_TEST".equals(l.eventType)));
    }
}
