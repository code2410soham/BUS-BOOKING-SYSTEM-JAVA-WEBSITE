package com.aeroline.service;

import com.aeroline.datastore.OtpStore;
import com.aeroline.model.*;
import com.aeroline.security.AerolineSecurityManager;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * EmailService – SMTP booking confirmations, OTP generation with attempt limits,
 * and email delivery status/error logging.
 *
 * Never pretends emails were sent when SMTP is not configured.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int OTP_TTL_MINUTES  = 10;
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final SecureRandom SR = new SecureRandom();

    private final JavaMailSender mailSender;
    private final OtpStore       otpStore;
    private final TicketService  ticketService;
    private final boolean        mailEnabled;
    private final String         smtpUsername;
    private final String         mailFrom;
    private final File           deliveryLogFile;

    @Autowired
    public EmailService(
            JavaMailSender mailSender,
            OtpStore otpStore,
            TicketService ticketService,
            @Value("${aeroline-mail.enabled:false}") boolean mailEnabled,
            @Value("${spring.mail.username:}") String smtpUsername,
            @Value("${aeroline-mail.from:noreply@aeroline.com}") String mailFrom,
            @Value("${aeroline.data-dir:../data}") String dataDir) {
        this.mailSender      = mailSender;
        this.otpStore        = otpStore;
        this.ticketService   = ticketService;
        this.mailEnabled     = mailEnabled;
        this.smtpUsername    = smtpUsername != null ? smtpUsername : "";
        this.mailFrom        = mailFrom;
        new File(dataDir).mkdirs();
        this.deliveryLogFile = new File(dataDir, "email_deliveries.txt");
    }

    // Convenience 5-arg constructor for unit tests
    public EmailService(JavaMailSender mailSender, OtpStore otpStore, TicketService ticketService,
                        boolean mailEnabled, String mailFrom) {
        this(mailSender, otpStore, ticketService, mailEnabled, mailEnabled ? "test@example.com" : "", mailFrom, "../data");
    }

    public boolean isSmtpConfigured() {
        return mailEnabled && !smtpUsername.isBlank();
    }

    // ─────────────────────── Email Delivery Log ─────────────────────────

    private synchronized void recordDelivery(String bookingId, String email, String status, String error) {
        String ts = LocalDateTime.now().format(FMT);
        String cleanErr = error == null ? "" : error.replace("|", "/").replace("\n", " ").replace("\r", "");
        try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(deliveryLogFile, true), StandardCharsets.UTF_8))) {
            pw.println(bookingId + "|" + (email == null ? "" : email) + "|" + status + "|" + ts + "|" + cleanErr);
        } catch (IOException ignored) {}
    }

    public synchronized List<EmailDelivery> getRecentDeliveries() {
        List<EmailDelivery> list = new ArrayList<>();
        if (!deliveryLogFile.exists()) return list;
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(deliveryLogFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] p = line.split("\\|", -1);
                if (p.length < 5) continue;
                list.add(new EmailDelivery(p[0], p[1], p[2], p[3], p[4]));
            }
        } catch (IOException ignored) {}
        Collections.reverse(list);
        return list;
    }

    // ─────────────────────── Booking Confirmation ───────────────────────

    public boolean sendBookingConfirmation(User user, Booking booking, Bus bus) {
        if (!isSmtpConfigured()) {
            log.warn("SMTP NOT CONFIGURED – booking confirmation email not sent for {}", booking.bookingId);
            recordDelivery(booking.bookingId, user.email, "NOT_CONFIGURED",
                    "SMTP not configured (set MAIL_ENABLED=true, SMTP_USERNAME, SMTP_PASSWORD)");
            return false;
        }
        if (user.email == null || user.email.isBlank()) {
            log.info("No email for user {} – skipping booking confirmation", user.username);
            recordDelivery(booking.bookingId, "", "SKIPPED", "Passenger has no email on file");
            return false;
        }
        try {
            byte[] pdfBytes = ticketService.generatePdfTicket(booking, bus, user);

            MimeMessage msg = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, pdfBytes != null, "UTF-8");
            helper.setFrom(mailFrom);
            helper.setTo(user.email);
            helper.setSubject("Booking Confirmed – " + booking.pnr + " | Aeroline Travels");
            helper.setText(buildConfirmationBody(user, booking, bus), true);

            if (pdfBytes != null) {
                helper.addAttachment("AerolineTicket_" + booking.bookingId + ".pdf",
                        () -> new java.io.ByteArrayInputStream(pdfBytes),
                        "application/pdf");
            }

            mailSender.send(msg);
            log.info("Booking confirmation email sent to {} for {}", user.email, booking.bookingId);
            recordDelivery(booking.bookingId, user.email, "SENT", "");
            return true;
        } catch (Exception e) {
            log.error("Failed to send booking confirmation email: {}", e.getMessage());
            recordDelivery(booking.bookingId, user.email, "FAILED", e.getMessage());
            return false;
        }
    }

    // ─────────────────────────── OTP / Forgot Password ──────────────────

    public enum OtpResult { SENT, NO_USER_EMAIL, SEND_FAILED, RATE_LIMITED, NOT_CONFIGURED }

    public OtpResult sendForgotPasswordOtp(String email) {
        if (email == null || email.isBlank()) return OtpResult.NO_USER_EMAIL;
        if (!isSmtpConfigured()) {
            log.warn("SMTP NOT CONFIGURED – cannot send OTP email to {}", email);
            return OtpResult.NOT_CONFIGURED;
        }

        otpStore.prune();
        List<OtpRecord> records = otpStore.load();

        long now = System.currentTimeMillis();
        Optional<OtpRecord> existing = records.stream()
                .filter(r -> r.email.equalsIgnoreCase(email) && !r.used && !r.isExpired())
                .filter(r -> (now - r.createdAt) < 120_000L)
                .findFirst();
        if (existing.isPresent()) {
            return OtpResult.RATE_LIMITED;
        }

        records.forEach(r -> { if (r.email.equalsIgnoreCase(email)) r.used = true; });

        String plainOtp = String.format("%06d", SR.nextInt(1_000_000));
        String hashedOtp = AerolineSecurityManager.hashPassword(plainOtp);

        OtpRecord record = new OtpRecord(
                email.toLowerCase(),
                hashedOtp,
                now + (OTP_TTL_MINUTES * 60_000L),
                false,
                now,
                0
        );
        records.add(record);
        otpStore.save(records);

        try {
            MimeMessage msg = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, false, "UTF-8");
            helper.setFrom(mailFrom);
            helper.setTo(email);
            helper.setSubject("Your Aeroline Password Reset OTP");
            helper.setText(buildOtpBody(plainOtp), true);
            mailSender.send(msg);
            log.info("OTP email sent to {}", email);
            return OtpResult.SENT;
        } catch (Exception e) {
            log.error("Failed to send OTP email to {}: {}", email, e.getMessage());
            record.used = true;
            otpStore.save(records);
            return OtpResult.SEND_FAILED;
        }
    }

    public enum VerifyResult { OK, INVALID, EXPIRED, USED, MAX_ATTEMPTS }

    public VerifyResult verifyOtp(String email, String plainOtp) {
        otpStore.prune();
        List<OtpRecord> records = otpStore.load();

        List<OtpRecord> candidates = records.stream()
                .filter(r -> r.email.equalsIgnoreCase(email))
                .filter(r -> !r.used)
                .toList();

        if (candidates.isEmpty()) return VerifyResult.INVALID;

        OtpRecord latest = candidates.get(candidates.size() - 1);
        if (latest.isExpired()) return VerifyResult.EXPIRED;
        if (latest.attempts >= MAX_OTP_ATTEMPTS) {
            latest.used = true;
            otpStore.save(records);
            return VerifyResult.MAX_ATTEMPTS;
        }

        boolean match = AerolineSecurityManager.verifyPassword(plainOtp, latest.hashedOtp);
        if (!match) {
            latest.attempts++;
            if (latest.attempts >= MAX_OTP_ATTEMPTS) {
                latest.used = true;
                otpStore.save(records);
                return VerifyResult.MAX_ATTEMPTS;
            }
            otpStore.save(records);
            return VerifyResult.INVALID;
        }

        latest.used = true;
        otpStore.save(records);
        return VerifyResult.OK;
    }

    @Scheduled(fixedDelay = 3_600_000L)
    public void pruneOtps() {
        otpStore.prune();
    }

    private String buildConfirmationBody(User user, Booking booking, Bus bus) {
        StringBuilder seats = new StringBuilder();
        for (int i = 0; i < booking.seatNumbers.size(); i++) {
            if (i > 0) seats.append(", ");
            seats.append(booking.seatNumbers.get(i));
        }
        return "<html><body style='font-family:Segoe UI,Arial,sans-serif;color:#1e293b;'>"
            + "<div style='max-width:600px;margin:0 auto;'>"
            + "<div style='background:#0a2342;color:#fff;padding:24px 32px;'>"
            + "<div style='font-size:20px;font-weight:700;letter-spacing:2px;'>AEROLINE TRAVELS</div>"
            + "<div style='font-size:12px;opacity:.7;margin-top:4px;'>BOOKING CONFIRMATION</div>"
            + "</div><div style='padding:24px 32px;'>"
            + "<p>Dear <strong>" + esc(user.fullName) + "</strong>,</p>"
            + "<p style='margin-top:12px;'>Your booking is confirmed. Here are your travel details:</p>"
            + "<table style='width:100%;border-collapse:collapse;margin-top:16px;'>"
            + row("PNR", booking.pnr) + row("Booking ID", booking.bookingId)
            + row("Bus", bus != null ? bus.busName + " (" + bus.busType + ")" : "")
            + row("Route", (bus != null ? bus.source : "") + " → " + (bus != null ? bus.destination : ""))
            + row("Departure", bus != null ? bus.depTime : "")
            + row("Journey Date", booking.date) + row("Seat(s)", seats.toString())
            + row("Passengers", String.valueOf(booking.passengers.size()))
            + row("Total Paid", String.format("₹%.2f (incl. 5%% GST)", booking.farePaid))
            + row("Status", booking.status)
            + "</table>"
            + "<p style='margin-top:16px;font-size:12px;color:#64748b;'>Your e-ticket PDF is attached to this email.</p>"
            + "</div></div></body></html>";
    }

    private String buildOtpBody(String otp) {
        return "<html><body style='font-family:Segoe UI,Arial,sans-serif;color:#1e293b;'>"
            + "<div style='max-width:480px;margin:0 auto;'>"
            + "<div style='background:#0a2342;color:#fff;padding:20px 28px;'>"
            + "<div style='font-size:18px;font-weight:700;letter-spacing:2px;'>AEROLINE TRAVELS</div>"
            + "</div><div style='padding:28px;'>"
            + "<h2 style='font-size:16px;'>Password Reset OTP</h2>"
            + "<p style='margin-top:12px;'>Use the OTP below to reset your password. Expires in <strong>"
            + OTP_TTL_MINUTES + " minutes</strong>.</p>"
            + "<div style='background:#f1f5f9;border-radius:8px;padding:20px;text-align:center;margin:20px 0;'>"
            + "<span style='font-size:32px;font-weight:700;letter-spacing:8px;color:#0a2342;'>" + otp + "</span>"
            + "</div></div></div></body></html>";
    }

    private String row(String label, String value) {
        return "<tr style='border-bottom:1px solid #f1f5f9;'>"
            + "<td style='padding:8px 4px;font-size:11px;color:#94a3b8;text-transform:uppercase;width:35%;'>" + esc(label) + "</td>"
            + "<td style='padding:8px 4px;font-size:13px;font-weight:600;'>" + esc(value) + "</td></tr>";
    }

    private String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
