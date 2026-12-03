package com.aeroline.service;

import com.aeroline.datastore.OtpStore;
import com.aeroline.model.*;
import com.aeroline.security.AerolineSecurityManager;
import com.aeroline.util.PathResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Centralized SMTP Email Service for Customer, Operator, and Admin modules.
 * Supports HTML templates, PDF ticket attachments, retry handling,
 * missing/unverified email detection, and delivery audit logging.
 *
 * Never pretends an email was sent when SMTP is not configured or delivery fails.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final SecureRandom SR = new SecureRandom();
    private static final int MAX_SEND_RETRIES = 2;

    private final JavaMailSender mailSender;
    private final OtpStore       otpStore;
    private final TicketService  ticketService;
    private final boolean        mailEnabled;
    private final String         emailProvider; // smtp | resend | brevo
    private final String         emailApiKey;
    private final String         smtpUsername;
    private final String         mailFrom;
    private final String         mailFromName;
    private final String         appBaseUrl;
    private final String         supportEmail;
    private final int            otpTtlMinutes;
    private final int            otpCooldownSeconds;
    private final int            otpMaxAttempts;
    private final File           deliveryLogFile;
    private final ExecutorService asyncExecutor = Executors.newFixedThreadPool(3);
    private final HttpClient     httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ObjectMapper   jsonMapper = new ObjectMapper();
    private JdbcTemplate         jdbc;

    @Autowired(required = false)
    public void setJdbcTemplate(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Autowired
    public EmailService(
            JavaMailSender mailSender,
            OtpStore otpStore,
            TicketService ticketService,
            @Value("${aeroline-mail.enabled:false}") boolean mailEnabled,
            @Value("${aeroline-mail.provider:smtp}") String emailProvider,
            @Value("${aeroline-mail.api-key:}") String emailApiKey,
            @Value("${spring.mail.username:}") String smtpUsername,
            @Value("${aeroline-mail.from:noreply@aeroline.com}") String mailFrom,
            @Value("${aeroline-mail.from-name:Aeroline Travels}") String mailFromName,
            @Value("${aeroline-mail.app-base-url:http://localhost:5173}") String appBaseUrl,
            @Value("${aeroline-mail.support-email:support@aeroline.com}") String supportEmail,
            @Value("${aeroline-mail.otp-ttl-minutes:10}") int otpTtlMinutes,
            @Value("${aeroline-mail.otp-cooldown-seconds:60}") int otpCooldownSeconds,
            @Value("${aeroline-mail.otp-max-attempts:5}") int otpMaxAttempts,
            @Value("${aeroline.data-dir:../data}") String dataDir) {
        this.mailSender         = mailSender;
        this.otpStore           = otpStore;
        this.ticketService      = ticketService;
        this.mailEnabled        = mailEnabled;
        this.emailProvider      = emailProvider != null ? emailProvider.trim().toLowerCase() : "smtp";
        this.emailApiKey        = emailApiKey != null ? emailApiKey.trim() : "";
        this.smtpUsername       = smtpUsername != null ? smtpUsername : "";
        this.mailFrom           = mailFrom != null && !mailFrom.isBlank() ? mailFrom : "noreply@aeroline.com";
        this.mailFromName       = mailFromName != null && !mailFromName.isBlank() ? mailFromName : "Aeroline Travels";
        this.appBaseUrl         = appBaseUrl != null ? appBaseUrl.replaceAll("/+$", "") : "http://localhost:5173";
        this.supportEmail       = supportEmail != null ? supportEmail : "support@aeroline.com";
        this.otpTtlMinutes      = Math.max(1, otpTtlMinutes);
        this.otpCooldownSeconds = Math.max(10, otpCooldownSeconds);
        this.otpMaxAttempts     = Math.max(1, otpMaxAttempts);
        String resolvedDir      = PathResolver.resolveDataDir(dataDir);
        new File(resolvedDir).mkdirs();
        this.deliveryLogFile    = new File(resolvedDir, "email_deliveries.txt");
    }

    // Convenience 13-arg constructor for tests
    public EmailService(JavaMailSender mailSender, OtpStore otpStore, TicketService ticketService,
                        boolean mailEnabled, String smtpUsername, String mailFrom, String mailFromName,
                        String appBaseUrl, String supportEmail, int otpTtlMinutes,
                        int otpCooldownSeconds, int otpMaxAttempts, String dataDir) {
        this(mailSender, otpStore, ticketService, mailEnabled, "smtp", "", smtpUsername, mailFrom,
                mailFromName, appBaseUrl, supportEmail, otpTtlMinutes, otpCooldownSeconds, otpMaxAttempts, dataDir);
    }

    // Convenience 7-arg constructor for existing unit tests
    public EmailService(JavaMailSender mailSender, OtpStore otpStore, TicketService ticketService,
                        boolean mailEnabled, String smtpUsername, String mailFrom, String dataDir) {
        this(mailSender, otpStore, ticketService, mailEnabled, smtpUsername, mailFrom,
                "Aeroline Travels", "http://localhost:5173", "support@aeroline.com",
                10, 60, 5, dataDir);
    }

    // Convenience 5-arg constructor for unit tests
    public EmailService(JavaMailSender mailSender, OtpStore otpStore, TicketService ticketService,
                        boolean mailEnabled, String mailFrom) {
        this(mailSender, otpStore, ticketService, mailEnabled,
                mailEnabled ? "test@example.com" : "", mailFrom, "Aeroline Travels",
                "http://localhost:5173", "support@aeroline.com", 10, 60, 5,
                PathResolver.resolveDataDir("../data"));
    }

    @PreDestroy
    public void shutdown() {
        asyncExecutor.shutdownNow();
    }

    public boolean isSmtpConfigured() {
        if (!mailEnabled) return false;
        if ("resend".equals(emailProvider) || "brevo".equals(emailProvider)) {
            return !emailApiKey.isBlank();
        }
        return !smtpUsername.isBlank();
    }

    public void sendAsync(Runnable task) {
        asyncExecutor.submit(() -> {
            try {
                task.run();
            } catch (Exception e) {
                log.error("Async email task error: {}", e.getMessage());
            }
        });
    }

    public Map<String, Object> getConfigStatus() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("configured", isSmtpConfigured());
        m.put("mailEnabled", mailEnabled);
        m.put("provider", emailProvider);
        m.put("senderAddress", mailFrom);
        m.put("senderName", mailFromName);
        m.put("otpTtlMinutes", otpTtlMinutes);
        m.put("otpCooldownSeconds", otpCooldownSeconds);
        m.put("otpMaxAttempts", otpMaxAttempts);
        return m;
    }

    // ─────────────────────── Email Delivery Log ─────────────────────────

    private synchronized void recordDelivery(String referenceId, String email, String eventType,
                                             String status, String error, int attempts) {
        String ts = LocalDateTime.now().format(FMT);
        String cleanErr = error == null ? "" : error.replace("|", "/").replace("\n", " ").replace("\r", "");
        String cleanRef = referenceId == null ? "" : referenceId.replace("|", "/");
        String cleanType = eventType == null ? "GENERAL" : eventType.replace("|", "/");
        if (jdbc != null) {
            jdbc.update(
                    "INSERT INTO email_deliveries (reference_id, email, event_type, status, sent_at, error, attempt_count) VALUES (?,?,?,?,?,?,?)",
                    cleanRef, email == null ? "" : email, cleanType, status, ts, cleanErr, attempts);
            return;
        }
        try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(deliveryLogFile, true), StandardCharsets.UTF_8))) {
            pw.println(cleanRef + "|" + (email == null ? "" : email) + "|" + cleanType
                    + "|" + status + "|" + ts + "|" + cleanErr + "|" + attempts);
        } catch (IOException ignored) {}
    }

    public synchronized List<EmailDelivery> getRecentDeliveries() {
        if (jdbc != null) {
            return jdbc.query(
                    "SELECT reference_id, email, event_type, status, sent_at, error, attempt_count FROM email_deliveries ORDER BY id DESC LIMIT 200",
                    (rs, rowNum) -> new EmailDelivery(
                            rs.getString("reference_id"),
                            rs.getString("email"),
                            rs.getString("event_type"),
                            rs.getString("status"),
                            rs.getString("sent_at"),
                            rs.getString("error"),
                            rs.getInt("attempt_count")
                    ));
        }
        List<EmailDelivery> list = new ArrayList<>();
        if (!deliveryLogFile.exists()) return list;
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(deliveryLogFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.replace("\uFEFF", "").trim();
                if (line.isEmpty()) continue;
                String[] p = line.split("\\|", -1);
                if (p.length >= 7) {
                    int att = 1;
                    try { att = Integer.parseInt(p[6]); } catch (Exception ignored) {}
                    list.add(new EmailDelivery(p[0], p[1], p[2], p[3], p[4], p[5], att));
                } else if (p.length >= 5) {
                    list.add(new EmailDelivery(p[0], p[1], "BOOKING_CONFIRMATION", p[2], p[3], p[4], 1));
                }
            }
        } catch (IOException ignored) {}
        Collections.reverse(list);
        return list;
    }

    // ─────────────────────── Core Send + Retry ──────────────────────────

    private boolean sendHtmlWithRetry(String referenceId, String eventType, String toEmail,
                                      String subject, String htmlBody,
                                      String attachmentName, byte[] attachmentBytes) {
        if (!isSmtpConfigured()) {
            log.warn("SMTP NOT CONFIGURED – {} email not sent for {}", eventType, referenceId);
            recordDelivery(referenceId, toEmail, eventType, "NOT_CONFIGURED",
                    "SMTP not configured (set MAIL_ENABLED=true, SMTP_USERNAME, SMTP_PASSWORD)", 0);
            return false;
        }
        if (toEmail == null || toEmail.isBlank()) {
            log.info("No email on file – skipping {} for {}", eventType, referenceId);
            recordDelivery(referenceId, "", eventType, "SKIPPED_NO_EMAIL",
                    "Recipient has no email address on file", 0);
            return false;
        }

        String lastErr = "";
        for (int attempt = 1; attempt <= MAX_SEND_RETRIES; attempt++) {
            try {
                if ("resend".equals(emailProvider)) {
                    sendViaResend(toEmail, subject, htmlBody, attachmentName, attachmentBytes);
                } else if ("brevo".equals(emailProvider)) {
                    sendViaBrevo(toEmail, subject, htmlBody, attachmentName, attachmentBytes);
                } else {
                    MimeMessage msg = mailSender.createMimeMessage();
                    boolean multipart = attachmentBytes != null && attachmentBytes.length > 0;
                    MimeMessageHelper helper = new MimeMessageHelper(msg, multipart, "UTF-8");
                    helper.setFrom(new InternetAddress(mailFrom, mailFromName, StandardCharsets.UTF_8.name()));
                    helper.setTo(toEmail);
                    helper.setSubject(subject);
                    helper.setText(htmlBody, true);

                    if (multipart) {
                        helper.addAttachment(attachmentName,
                                () -> new ByteArrayInputStream(attachmentBytes),
                                "application/pdf");
                    }

                    mailSender.send(msg);
                }
                log.info("{} email sent via {} to {} (ref={}, attempt={})", eventType, emailProvider, toEmail, referenceId, attempt);
                recordDelivery(referenceId, toEmail, eventType, "SENT", "", attempt);
                return true;
            } catch (Exception e) {
                lastErr = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                log.warn("{} email attempt {} via {} failed for {}: {}", eventType, attempt, emailProvider, toEmail, lastErr);
                if (attempt < MAX_SEND_RETRIES) {
                    try { Thread.sleep(300L); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
                }
            }
        }
        recordDelivery(referenceId, toEmail, eventType, "FAILED", lastErr, MAX_SEND_RETRIES);
        return false;
    }

    private void sendViaResend(String toEmail, String subject, String htmlBody,
                               String attachmentName, byte[] attachmentBytes) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("from", mailFromName + " <" + mailFrom + ">");
        payload.put("to", List.of(toEmail));
        payload.put("subject", subject);
        payload.put("html", htmlBody);
        if (attachmentBytes != null && attachmentBytes.length > 0) {
            payload.put("attachments", List.of(Map.of(
                    "filename", attachmentName,
                    "content", Base64.getEncoder().encodeToString(attachmentBytes)
            )));
        }
        String json = jsonMapper.writeValueAsString(payload);
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://api.resend.com/emails"))
                .header("Authorization", "Bearer " + emailApiKey)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("Resend API HTTP " + resp.statusCode() + ": " + resp.body());
        }
    }

    private void sendViaBrevo(String toEmail, String subject, String htmlBody,
                              String attachmentName, byte[] attachmentBytes) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sender", Map.of("name", mailFromName, "email", mailFrom));
        payload.put("to", List.of(Map.of("email", toEmail)));
        payload.put("subject", subject);
        payload.put("htmlContent", htmlBody);
        if (attachmentBytes != null && attachmentBytes.length > 0) {
            payload.put("attachment", List.of(Map.of(
                    "name", attachmentName,
                    "content", Base64.getEncoder().encodeToString(attachmentBytes)
            )));
        }
        String json = jsonMapper.writeValueAsString(payload);
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://api.brevo.com/v3/smtp/email"))
                .header("api-key", emailApiKey)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("Brevo API HTTP " + resp.statusCode() + ": " + resp.body());
        }
    }

    private boolean sendToVerifiedUser(User user, String referenceId, String eventType,
                                       String subject, String htmlBody,
                                       String attachmentName, byte[] attachmentBytes) {
        if (user == null || user.email == null || user.email.isBlank()) {
            recordDelivery(referenceId, "", eventType, "SKIPPED_NO_EMAIL",
                    "User has no email address on file", 0);
            return false;
        }
        if (!user.emailVerified) {
            recordDelivery(referenceId, user.email, eventType, "SKIPPED_UNVERIFIED",
                    "User email is unverified; prompt user to verify in Profile", 0);
            return false;
        }
        return sendHtmlWithRetry(referenceId, eventType, user.email, subject, htmlBody, attachmentName, attachmentBytes);
    }

    // ─────────────────────── Automated Booking & Transaction Emails ─────

    public boolean sendBookingConfirmation(User user, Booking booking, Bus bus) {
        if (user == null) {
            recordDelivery(booking.bookingId, "", "BOOKING_CONFIRMATION", "SKIPPED_NO_EMAIL", "User record missing", 0);
            return false;
        }
        if (user.email == null || user.email.isBlank()) {
            recordDelivery(booking.bookingId, "", "BOOKING_CONFIRMATION", "SKIPPED_NO_EMAIL", "Passenger has no email on file", 0);
            return false;
        }
        if (!user.emailVerified) {
            recordDelivery(booking.bookingId, user.email, "BOOKING_CONFIRMATION", "SKIPPED_UNVERIFIED",
                    "Passenger email is unverified", 0);
            return false;
        }
        byte[] pdfBytes = ticketService.generatePdfTicket(booking, bus, user);
        return sendHtmlWithRetry(
                booking.bookingId,
                "BOOKING_CONFIRMATION",
                user.email,
                "Booking Confirmed – " + booking.pnr + " | Aeroline Travels",
                buildConfirmationBody(user, booking, bus),
                "AerolineTicket_" + booking.bookingId + ".pdf",
                pdfBytes
        );
    }

    public boolean sendPaymentNotification(User user, Booking booking, Payment payment) {
        boolean ok = "SUCCESSFUL".equalsIgnoreCase(payment.status);
        String subject = (ok ? "Payment Confirmed" : "Payment Update (" + payment.status + ")")
                + " – " + booking.pnr + " | Aeroline Travels";
        String body = wrapLayout(
                ok ? "Payment Confirmed" : "Payment Status Update",
                "<p>Dear <strong>" + esc(user.fullName) + "</strong>,</p>"
                + "<p>Your payment for booking <strong>" + esc(booking.pnr) + "</strong> has status: "
                + "<strong>" + esc(payment.status) + "</strong>.</p>"
                + infoTable(new String[][]{
                        {"Payment Ref", payment.paymentRef},
                        {"Booking ID", booking.bookingId},
                        {"Method", payment.method},
                        {"Amount", "Rs. " + String.format("%.2f", payment.amount)},
                        {"Status", payment.status}
                })
        );
        return sendToVerifiedUser(user, booking.bookingId, "PAYMENT_" + payment.status, subject, body, null, null);
    }

    public boolean sendCancellationNotification(User user, Booking booking, Bus bus, CancellationRecord cr) {
        String subject = "Booking Cancelled & Refund Update – " + booking.pnr + " | Aeroline Travels";
        String body = wrapLayout(
                "Booking Cancellation Confirmation",
                "<p>Dear <strong>" + esc(user.fullName) + "</strong>,</p>"
                + "<p>Your reservation <strong>" + esc(booking.pnr) + "</strong> has been cancelled and seats have been released.</p>"
                + infoTable(new String[][]{
                        {"Cancel Reference", cr.cancelRef},
                        {"Booking ID", booking.bookingId},
                        {"PNR", booking.pnr},
                        {"Route", bus != null ? bus.source + " → " + bus.destination : booking.busId},
                        {"Original Fare", "Rs. " + String.format("%.2f", cr.originalFare)},
                        {"Refund Amount", "Rs. " + String.format("%.2f", cr.refundAmount)},
                        {"Refund Status", cr.refundStatus},
                        {"Reason", cr.reason}
                })
        );
        return sendToVerifiedUser(user, booking.bookingId, "CANCELLATION", subject, body, null, null);
    }

    public boolean sendRefundStatusUpdate(User user, CancellationRecord cr) {
        String subject = "Refund Status Updated (" + cr.refundStatus + ") – " + cr.cancelRef + " | Aeroline Travels";
        String body = wrapLayout(
                "Refund Status Update",
                "<p>Dear <strong>" + esc(user.fullName) + "</strong>,</p>"
                + "<p>Your refund for cancellation <strong>" + esc(cr.cancelRef) + "</strong> has been updated.</p>"
                + infoTable(new String[][]{
                        {"Cancel Reference", cr.cancelRef},
                        {"Booking ID", cr.bookingId},
                        {"Refund Amount", "Rs. " + String.format("%.2f", cr.refundAmount)},
                        {"Refund Status", cr.refundStatus},
                        {"Details", cr.reason}
                })
        );
        return sendToVerifiedUser(user, cr.bookingId, "REFUND_UPDATE", subject, body, null, null);
    }

    public boolean sendRescheduleConfirmation(User user, Booking booking, Bus bus) {
        if (user == null || user.email == null || user.email.isBlank()) {
            recordDelivery(booking.bookingId, "", "BOOKING_RESCHEDULED", "SKIPPED_NO_EMAIL", "Passenger has no email on file", 0);
            return false;
        }
        if (!user.emailVerified) {
            recordDelivery(booking.bookingId, user.email, "BOOKING_RESCHEDULED", "SKIPPED_UNVERIFIED",
                    "Passenger email is unverified", 0);
            return false;
        }
        byte[] pdfBytes = ticketService.generatePdfTicket(booking, bus, user);
        String subject = "Booking Rescheduled – " + booking.pnr + " | Aeroline Travels";
        String body = wrapLayout(
                "Journey Rescheduled",
                "<p>Dear <strong>" + esc(user.fullName) + "</strong>,</p>"
                + "<p>Your booking <strong>" + esc(booking.pnr) + "</strong> has been rescheduled. Your updated PDF ticket is attached.</p>"
                + infoTable(new String[][]{
                        {"PNR", booking.pnr},
                        {"Booking ID", booking.bookingId},
                        {"Bus", bus != null ? bus.busName + " (" + bus.busId + ")" : booking.busId},
                        {"Route", bus != null ? bus.source + " → " + bus.destination : "—"},
                        {"New Journey Date", booking.date},
                        {"Departure", bus != null ? bus.depTime : "—"},
                        {"Updated Seats", booking.seatNumbers.toString()}
                })
        );
        return sendHtmlWithRetry(
                booking.bookingId, "BOOKING_RESCHEDULED", user.email, subject, body,
                "AerolineTicket_" + booking.bookingId + ".pdf", pdfBytes
        );
    }

    public boolean sendScheduleNotice(User user, Booking booking, Bus bus, String noticeType, String details) {
        String subject = "Service Notice (" + noticeType + ") – " + booking.pnr + " | Aeroline Travels";
        String body = wrapLayout(
                "Important Schedule Notice: " + esc(noticeType),
                "<p>Dear <strong>" + esc(user.fullName) + "</strong>,</p>"
                + "<p>There is an important operational update affecting your upcoming journey:</p>"
                + infoTable(new String[][]{
                        {"PNR", booking.pnr},
                        {"Bus", bus.busName + " (" + bus.busId + ")"},
                        {"Route", bus.source + " → " + bus.destination},
                        {"Journey Date", booking.date},
                        {"Departure Time", bus.depTime},
                        {"Bus Status", bus.status},
                        {"Update Details", details}
                })
        );
        return sendToVerifiedUser(user, booking.bookingId, "SCHEDULE_NOTICE", subject, body, null, null);
    }

    public boolean sendPasswordResetConfirmation(User user) {
        String subject = "Password Changed / Reset Confirmation | Aeroline Travels";
        String body = wrapLayout(
                "Security Notification",
                "<p>Dear <strong>" + esc(user.fullName) + "</strong>,</p>"
                + "<p>Your Aeroline Travels account password was recently updated. If you did not perform this change, please contact support immediately at "
                + esc(supportEmail) + ".</p>"
        );
        return sendToVerifiedUser(user, user.username, "SECURITY_PASSWORD_RESET", subject, body, null, null);
    }

    public boolean sendTestEmail(String toEmail) {
        String body = wrapLayout(
                "SMTP Connection Test",
                "<p>This is a live SMTP verification message from <strong>Aeroline Travels</strong>.</p>"
                + "<p>Your centralized SMTP configuration is working properly.</p>"
        );
        return sendHtmlWithRetry("SMTP-TEST", "SMTP_TEST", toEmail,
                "SMTP Test Successful | Aeroline Travels", body, null, null);
    }

    // ─────────────────────────── OTP & Verification ─────────────────────

    public enum OtpResult { SENT, NO_USER_EMAIL, SEND_FAILED, RATE_LIMITED, NOT_CONFIGURED }

    public OtpResult sendForgotPasswordOtp(String email) {
        return sendForgotPasswordEmail(email, null);
    }

    public OtpResult sendForgotPasswordEmail(String email, String resetToken) {
        String resetLink = null;
        if (resetToken != null && !resetToken.isBlank()) {
            resetLink = appBaseUrl + "/forgot-password?token="
                    + URLEncoder.encode(resetToken, StandardCharsets.UTF_8)
                    + "&email=" + URLEncoder.encode(email, StandardCharsets.UTF_8);
        }
        return dispatchOtpEmail(email, "PASSWORD_RESET_OTP",
                "Password Reset OTP & Link | Aeroline Travels",
                buildOtpBody(null, "Password Reset", resetLink));
    }

    public OtpResult sendEmailVerificationOtp(String email, String purposeLabel) {
        return dispatchOtpEmail(email, "EMAIL_VERIFICATION_OTP",
                "Verify Your Email Address | Aeroline Travels",
                buildOtpBody(null, purposeLabel != null ? purposeLabel : "Email Verification", null));
    }

    private OtpResult dispatchOtpEmail(String email, String eventType, String subject, String htmlTemplateWithPlaceholder) {
        if (email == null || email.isBlank()) return OtpResult.NO_USER_EMAIL;
        if (!isSmtpConfigured()) {
            log.warn("SMTP NOT CONFIGURED – cannot send {} email", eventType);
            recordDelivery("OTP", email, eventType, "NOT_CONFIGURED", "SMTP not configured", 0);
            return OtpResult.NOT_CONFIGURED;
        }

        otpStore.prune();
        List<OtpRecord> records = otpStore.load();

        long now = System.currentTimeMillis();
        Optional<OtpRecord> existing = records.stream()
                .filter(r -> r.email.equalsIgnoreCase(email) && !r.used && !r.isExpired())
                .filter(r -> (now - r.createdAt) < (otpCooldownSeconds * 1000L))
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
                now + (otpTtlMinutes * 60_000L),
                false,
                now,
                0
        );
        records.add(record);
        otpStore.save(records);

        String body = htmlTemplateWithPlaceholder.replace("{{OTP_CODE}}", plainOtp);
        boolean ok = sendHtmlWithRetry("OTP", eventType, email, subject, body, null, null);
        if (!ok) {
            record.used = true;
            otpStore.save(records);
            return OtpResult.SEND_FAILED;
        }
        return OtpResult.SENT;
    }

    public enum VerifyResult { OK, INVALID, EXPIRED, USED, MAX_ATTEMPTS }

    public VerifyResult verifyOtp(String email, String plainOtp) {
        if (email == null || plainOtp == null) return VerifyResult.INVALID;
        otpStore.prune();
        List<OtpRecord> records = otpStore.load();

        List<OtpRecord> candidates = records.stream()
                .filter(r -> r.email.equalsIgnoreCase(email.trim()))
                .filter(r -> !r.used)
                .toList();

        if (candidates.isEmpty()) return VerifyResult.INVALID;

        OtpRecord latest = candidates.get(candidates.size() - 1);
        if (latest.isExpired()) return VerifyResult.EXPIRED;
        if (latest.attempts >= otpMaxAttempts) {
            latest.used = true;
            otpStore.save(records);
            return VerifyResult.MAX_ATTEMPTS;
        }

        boolean match = AerolineSecurityManager.verifyPassword(plainOtp.trim(), latest.hashedOtp);
        if (!match) {
            latest.attempts++;
            if (latest.attempts >= otpMaxAttempts) {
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

    // ─────────────────────────── HTML Templates ─────────────────────────

    private String buildConfirmationBody(User user, Booking booking, Bus bus) {
        return wrapLayout(
                "Booking Confirmed",
                "<p>Dear <strong>" + esc(user.fullName) + "</strong>,</p>"
                + "<p>Your bus reservation has been confirmed. Your PDF e-ticket is attached to this email.</p>"
                + infoTable(new String[][]{
                        {"PNR", booking.pnr},
                        {"Booking ID", booking.bookingId},
                        {"Bus", bus != null ? bus.busName + " (" + bus.busType + ")" : booking.busId},
                        {"Route", bus != null ? bus.source + " → " + bus.destination : "—"},
                        {"Journey Date", booking.date + (bus != null ? " at " + bus.depTime : "")},
                        {"Seats", booking.seatNumbers.toString()},
                        {"Fare Paid", "Rs. " + String.format("%.2f", booking.farePaid)},
                        {"Payment Status", booking.paymentStatus}
                })
        );
    }

    private String buildOtpBody(String otp, String title, String resetLink) {
        String codeToken = otp != null ? otp : "{{OTP_CODE}}";
        String linkBlock = resetLink != null
                ? "<p style='margin-top:16px;'>Or click the single-use reset button below (expires in 15 minutes):</p>"
                  + "<p><a href='" + resetLink + "' style='display:inline-block;background:#1a6fbd;color:#ffffff;padding:10px 20px;border-radius:6px;text-decoration:none;font-weight:600;'>Reset Password</a></p>"
                : "";
        return wrapLayout(
                esc(title),
                "<p>Use the one-time verification code below:</p>"
                + "<div style='margin:20px 0;padding:16px;background:#f8f9fb;border:1px solid #e2e8f0;border-radius:8px;text-align:center;'>"
                + "<span style='font-size:28px;font-weight:700;letter-spacing:6px;color:#0a2342;'>" + codeToken + "</span>"
                + "</div>"
                + "<p style='font-size:13px;color:#64748b;'>This code expires in <strong>" + otpTtlMinutes + " minutes</strong> and can only be used once.</p>"
                + linkBlock
        );
    }

    private String wrapLayout(String heading, String innerHtml) {
        return "<!DOCTYPE html><html><body style='margin:0;padding:0;background:#f8f9fb;font-family:Inter,Arial,sans-serif;color:#1e293b;'>"
                + "<div style='max-width:600px;margin:24px auto;background:#ffffff;border-radius:10px;overflow:hidden;border:1px solid #e2e8f0;'>"
                + "<div style='background:#0a2342;padding:20px 24px;color:#ffffff;'>"
                + "<div style='font-size:18px;font-weight:700;'>Aeroline <span style='color:#3d8fd4;font-weight:300;'>Travels</span></div>"
                + "<div style='font-size:13px;color:#cbd5e1;margin-top:4px;'>" + heading + "</div>"
                + "</div>"
                + "<div style='padding:24px;font-size:14px;line-height:1.6;'>" + innerHtml + "</div>"
                + "<div style='background:#f8f9fb;padding:14px 24px;border-top:1px solid #e2e8f0;font-size:12px;color:#64748b;'>"
                + "Need help? Contact us at <a href='mailto:" + esc(supportEmail) + "' style='color:#1a6fbd;'>" + esc(supportEmail) + "</a> · Aeroline Travels Reservation System"
                + "</div></div></body></html>";
    }

    private String infoTable(String[][] rows) {
        StringBuilder sb = new StringBuilder("<table style='width:100%;border-collapse:collapse;margin-top:14px;font-size:13px;'>");
        for (String[] row : rows) {
            sb.append("<tr>")
              .append("<td style='padding:8px 10px;border-bottom:1px solid #f1f5f9;color:#64748b;width:40%;'>").append(esc(row[0])).append("</td>")
              .append("<td style='padding:8px 10px;border-bottom:1px solid #f1f5f9;font-weight:600;color:#0a2342;'>").append(esc(row[1])).append("</td>")
              .append("</tr>");
        }
        sb.append("</table>");
        return sb.toString();
    }

    private String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
