package com.aeroline.service;

import com.aeroline.model.*;
import com.aeroline.service.storage.LocalTicketStorageService;
import com.aeroline.service.storage.TicketStorageService;
import com.aeroline.util.PathResolver;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.Random;

/**
 * TicketService – generates HTML and PDF e-tickets, persists them via
 * TicketStorageService (Local or Supabase Storage), and records artifact metadata in PostgreSQL.
 */
@Service
public class TicketService {

    private final String ticketsDir;
    private final TicketStorageService storageService;
    private JdbcTemplate jdbc;
    private static final Random RANDOM = new Random();
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    public TicketService(TicketStorageService storageService,
                         @Value("${aeroline.tickets-dir:../tickets}") String ticketsDir) {
        this.storageService = storageService;
        this.ticketsDir = PathResolver.resolveTicketsDir(ticketsDir);
        new File(this.ticketsDir).mkdirs();
    }

    // Convenience constructor for standalone unit tests
    public TicketService(String ticketsDir) {
        this(new LocalTicketStorageService(ticketsDir), ticketsDir);
    }

    @Autowired(required = false)
    public void setJdbcTemplate(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public static boolean isPNRValid(String pnr) {
        return pnr != null && (pnr.matches("^[A-Z0-9]{10}$") || pnr.matches("^PNR-\\d{8}-\\d{5}$"));
    }

    // ─────────────────────────────── HTML Ticket ────────────────────────────────

    /**
     * Generates an HTML e-ticket file.
     * Returns the file path on success, null on failure.
     */
    public String generateHtmlTicket(Booking booking, Bus bus, User user) {
        String objectKey = htmlObjectKey(booking.bookingId);

        double base = bus != null ? (bus.fare * booking.seatNumbers.size()) : booking.farePaid / 1.05;
        double gst  = booking.farePaid - base;

        String qrData = booking.pnr + " | " + booking.bookingId;
        String qrUrl  = "https://api.qrserver.com/v1/create-qr-code/?size=120x120&data="
                + qrData.replace(" ", "%20").replace("|", "%7C");

        StringBuilder passengerRows = new StringBuilder();
        for (Passenger p : booking.passengers) {
            passengerRows.append("<div class=\"passenger-row\"><span>")
                    .append(htmlEnc(p.name)).append("</span><span>Age: ").append(p.age)
                    .append("</span><span>").append(p.gender == 'M' ? "Male" :
                            p.gender == 'F' ? "Female" : "Other")
                    .append("</span></div>\n");
        }

        StringBuilder seatStr = new StringBuilder();
        for (int i = 0; i < booking.seatNumbers.size(); i++) {
            if (i > 0) seatStr.append(", ");
            seatStr.append(booking.seatNumbers.get(i));
        }

        String dayName = "";
        try { dayName = " (" + LocalDate.parse(booking.date).getDayOfWeek().name() + ")"; }
        catch (Exception ignored) {}

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(baos, StandardCharsets.UTF_8))) {

            pw.println("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\">");
            pw.println("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">");
            pw.println("<title>Ticket " + htmlEnc(booking.pnr) + " – Aeroline Travels</title>");
            pw.println("<style>" + TICKET_CSS + "</style></head><body>");
            pw.println("<div class=\"ticket-wrapper\">");
            pw.println("<div class=\"ticket\">");

            // Header
            pw.println("<div class=\"ticket-header\">");
            pw.println("<div class=\"brand\">AEROLINE TRAVELS</div>");
            pw.println("<div class=\"ticket-title\">E-TICKET / BOARDING PASS</div>");
            pw.println("<div class=\"pnr-block\">PNR: <span class=\"pnr\">"
                    + htmlEnc(booking.pnr) + "</span></div></div>");

            // Status badge
            String statusClass = "BOOKED".equals(booking.status) ? "status-booked" : "status-cancelled";
            pw.println("<div class=\"status-bar\"><span class=\"status-badge " + statusClass + "\">"
                    + htmlEnc(booking.status) + "</span></div>");

            // Body
            pw.println("<div class=\"ticket-body\">");
            pw.println("<div class=\"ticket-main\">");
            pw.println("<div class=\"route-banner\">");
            pw.println("<div class=\"city\">" + htmlEnc(bus != null ? bus.source : "") + "</div>");
            pw.println("<div class=\"arrow-line\"><div class=\"arrow\"></div></div>");
            pw.println("<div class=\"city\">" + htmlEnc(bus != null ? bus.destination : "") + "</div></div>");

            // Details grid
            pw.println("<div class=\"details-grid\">");
            pw.println(detailRow("Booking ID",   booking.bookingId));
            pw.println(detailRow("Bus Name",     bus != null ? bus.busName : ""));
            pw.println(detailRow("Bus Type",     bus != null ? bus.busType : ""));
            pw.println(detailRow("Departure",    bus != null ? bus.depTime : ""));
            pw.println(detailRow("Journey Date", booking.date + dayName));
            pw.println(detailRow("Seats",        seatStr.toString()));
            pw.println(detailRow("Arrival",      bus != null ? bus.arrTime : ""));
            pw.println(detailRow("Payment Ref",  booking.paymentRef));
            pw.println("</div>");

            // Passengers
            pw.println("<div class=\"passengers\">");
            pw.println("<div class=\"p-title\">Passenger Manifest</div>");
            pw.println(passengerRows);
            pw.println("</div>");
            pw.println("</div>"); // ticket-main

            // QR sidebar
            pw.println("<div class=\"ticket-sidebar\"><div class=\"qr-wrapper\">");
            pw.println("<img class=\"qr-code\" src=\"" + qrUrl + "\" alt=\"QR Code\">");
            pw.println("<div class=\"qr-label\">Security Pass</div>");
            pw.println("</div></div>");
            pw.println("</div>"); // ticket-body

            // Footer
            pw.println("<div class=\"footer\">");
            pw.println("<div class=\"fare-info\">");
            pw.println("<div class=\"total-label\">Total Paid</div>");
            pw.printf("<div class=\"total-amount\">&#8377;%.2f</div>%n", booking.farePaid);
            pw.printf("<div class=\"fare-breakdown\">Base: &#8377;%.2f + GST 5%%: &#8377;%.2f</div>%n", base, gst);
            pw.println("</div>");
            pw.println("<div class=\"booking-id-footer\">" + htmlEnc(booking.bookingId) + "</div>");
            pw.println("</div>"); // footer

            pw.println("</div>"); // ticket
            pw.println("<button class=\"print-btn\" onclick=\"window.print()\">Print E-Ticket as PDF</button>");
            pw.println("</div>"); // ticket-wrapper
            pw.println("</body></html>");
            pw.flush();
        } catch (Exception e) {
            return null;
        }

        byte[] htmlBytes = baos.toByteArray();
        storageService.putObject(objectKey, htmlBytes, "text/html; charset=UTF-8");
        recordArtifactMetadata(booking.bookingId, booking.pnr, booking.username,
                "HTML", objectKey, "text/html; charset=UTF-8", htmlBytes);
        if ("LOCAL".equals(storageService.providerName())) {
            return new File(ticketsDir, "ticket_" + booking.bookingId + ".html").getAbsolutePath();
        }
        return objectKey;
    }

    // ─────────────────────────────── PDF Ticket ─────────────────────────────────

    /**
     * Generates a PDF e-ticket using openhtmltopdf.
     * Returns the byte array of the PDF, or null on failure.
     * The PDF is also saved to tickets/ directory for caching.
     */
    public byte[] generatePdfTicket(Booking booking, Bus bus, User user) {
        // Build self-contained HTML (no external resources for PDF rendering)
        double base = bus != null ? (bus.fare * booking.seatNumbers.size()) : booking.farePaid / 1.05;
        double gst  = booking.farePaid - base;

        StringBuilder passengerRows = new StringBuilder();
        for (Passenger p : booking.passengers) {
            passengerRows.append("<tr><td>").append(htmlEnc(p.name))
                    .append("</td><td>").append(p.age)
                    .append("</td><td>").append(p.gender == 'M' ? "Male" : p.gender == 'F' ? "Female" : "Other")
                    .append("</td></tr>\n");
        }

        StringBuilder seatStr = new StringBuilder();
        for (int i = 0; i < booking.seatNumbers.size(); i++) {
            if (i > 0) seatStr.append(", ");
            seatStr.append(booking.seatNumbers.get(i));
        }

        String dayName = "";
        try { dayName = " (" + LocalDate.parse(booking.date).getDayOfWeek().name() + ")"; }
        catch (Exception ignored) {}

        String html = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.0 Strict//EN\""
            + " \"http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd\">"
            + "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head>"
            + "<meta http-equiv=\"Content-Type\" content=\"text/html; charset=UTF-8\"/>"
            + "<title>Ticket " + htmlEnc(booking.pnr) + "</title>"
            + "<style>" + PDF_CSS + "</style></head><body>"
            + "<div class=\"wrapper\">"
            + "<div class=\"header\">"
            + "<div class=\"brand\">AEROLINE TRAVELS</div>"
            + "<div class=\"tagline\">E-TICKET / BOARDING PASS</div>"
            + "<div class=\"pnr\">PNR: " + htmlEnc(booking.pnr) + "</div>"
            + "</div>"
            + "<div class=\"status-bar\">"
            + "<span class=\"badge " + ("BOOKED".equals(booking.status) ? "badge-ok" : "badge-cancel") + "\">"
            + htmlEnc(booking.status) + "</span>"
            + "</div>"
            + "<div class=\"route\">"
            + "<div class=\"city\">" + htmlEnc(bus != null ? bus.source : "") + "</div>"
            + "<div class=\"arrow\">&#8594;</div>"
            + "<div class=\"city\">" + htmlEnc(bus != null ? bus.destination : "") + "</div>"
            + "</div>"
            + "<table class=\"details\"><tbody>"
            + tr("Booking ID",   booking.bookingId)
            + tr("Bus Name",     bus != null ? bus.busName : "")
            + tr("Bus Type",     bus != null ? bus.busType : "")
            + tr("Departure",    bus != null ? bus.depTime : "")
            + tr("Arrival",      bus != null ? bus.arrTime : "")
            + tr("Journey Date", booking.date + dayName)
            + tr("Seat(s)",      seatStr.toString())
            + tr("Payment Ref",  booking.paymentRef)
            + "</tbody></table>"
            + "<div class=\"p-section\">"
            + "<div class=\"p-title\">PASSENGER MANIFEST</div>"
            + "<table class=\"passengers\"><thead>"
            + "<tr><th>Name</th><th>Age</th><th>Gender</th></tr>"
            + "</thead><tbody>" + passengerRows + "</tbody></table>"
            + "</div>"
            + "<div class=\"footer\">"
            + "<div class=\"fare\">"
            + "<div class=\"total\">Total Paid: &#8377;" + String.format("%.2f", booking.farePaid) + "</div>"
            + "<div class=\"breakdown\">Base: &#8377;" + String.format("%.2f", base)
            + " + GST 5%: &#8377;" + String.format("%.2f", gst) + "</div>"
            + "</div>"
            + "<div class=\"bid\">" + htmlEnc(booking.bookingId) + "</div>"
            + "</div>"
            + "</div></body></html>";

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.withHtmlContent(html, null);
            builder.toStream(baos);
            builder.run();
            byte[] pdf = baos.toByteArray();

            // Store PDF in configured storage (Local or Supabase Storage) & record metadata
            String objectKey = pdfObjectKey(booking.bookingId);
            storageService.putObject(objectKey, pdf, "application/pdf");
            recordArtifactMetadata(booking.bookingId, booking.pnr, booking.username,
                    "PDF", objectKey, "application/pdf", pdf);

            return pdf;
        } catch (Exception e) {
            return null;
        }
    }

    public Optional<byte[]> getHtmlTicketBytes(String bookingId) {
        return storageService.getObject(htmlObjectKey(bookingId));
    }

    public Optional<byte[]> getPdfTicketBytes(String bookingId) {
        return storageService.getObject(pdfObjectKey(bookingId));
    }

    public Optional<String> getPdfPresignedUrl(String bookingId, int expirySeconds) {
        return storageService.generatePresignedGetUrl(pdfObjectKey(bookingId), expirySeconds);
    }

    public static String htmlObjectKey(String bookingId) {
        return "tickets/ticket_" + bookingId + ".html";
    }

    public static String pdfObjectKey(String bookingId) {
        return "tickets/ticket_" + bookingId + ".pdf";
    }

    public void recordArtifactMetadata(String bookingId, String artifactType,
                                       String objectKey, String contentType, byte[] bytes) {
        recordArtifactMetadata(bookingId, "", "", artifactType, objectKey, contentType, bytes);
    }

    public void recordArtifactMetadata(String bookingId, String pnr, String ownerUsername,
                                       String artifactType, String objectKey, String contentType, byte[] bytes) {
        if (jdbc == null) return;
        try {
            String checksum = sha256Hex(bytes);
            String now = LocalDateTime.now().format(TS_FMT);
            String safePnr = pnr != null ? pnr : "";
            String safeOwner = ownerUsername != null ? ownerUsername : "";
            int updated = jdbc.update(
                    "UPDATE ticket_artifacts SET pnr=?, owner_username=?, storage_provider=?, object_key=?, content_type=?, size_bytes=?, sha256_checksum=?, created_at=? WHERE booking_id=? AND artifact_type=?",
                    safePnr, safeOwner, storageService.providerName(), objectKey, contentType, bytes.length, checksum, now, bookingId, artifactType);
            if (updated == 0) {
                jdbc.update(
                        "INSERT INTO ticket_artifacts (booking_id, pnr, owner_username, artifact_type, storage_provider, object_key, content_type, size_bytes, sha256_checksum, created_at) VALUES (?,?,?,?,?,?,?,?,?,?)",
                        bookingId, safePnr, safeOwner, artifactType, storageService.providerName(), objectKey, contentType, bytes.length, checksum, now);
            }
        } catch (Exception ignored) {}
    }

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] dig = md.digest(data);
            StringBuilder sb = new StringBuilder(dig.length * 2);
            for (byte b : dig) sb.append(String.format("%02x", b & 0xFF));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /** Returns cached PDF file (local dev fallback), or null if not yet generated. */
    public File getPdfFile(String bookingId) {
        File f = new File(ticketsDir, "ticket_" + bookingId + ".pdf");
        return f.exists() ? f : null;
    }

    public File getTicketFile(String bookingId) {
        return new File(ticketsDir, "ticket_" + bookingId + ".html");
    }

    // ─────────────────────────────── Helpers ────────────────────────────────────

    private String detailRow(String label, String value) {
        return "<div><div class=\"label\">" + htmlEnc(label) + "</div>"
                + "<div class=\"value\">" + htmlEnc(value) + "</div></div>";
    }

    private String tr(String label, String value) {
        return "<tr><td class=\"k\">" + htmlEnc(label) + "</td><td class=\"v\">" + htmlEnc(value) + "</td></tr>\n";
    }

    private String htmlEnc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    // ─────────────────────────────── CSS ────────────────────────────────────────

    private static final String TICKET_CSS =
        "* { box-sizing: border-box; margin: 0; padding: 0; }" +
        "body { background: #f0f2f5; font-family: 'Segoe UI', system-ui, sans-serif;" +
        "  display: flex; justify-content: center; align-items: flex-start;" +
        "  min-height: 100vh; padding: 32px 16px; }" +
        ".ticket-wrapper { width: 100%; max-width: 820px; }" +
        ".ticket { background: #fff; border-radius: 12px; box-shadow: 0 4px 24px rgba(0,0,0,.12); overflow: hidden; }" +
        ".ticket-header { background: #0a2342; color: #fff; padding: 24px 32px;" +
        "  display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px; }" +
        ".brand { font-size: 20px; font-weight: 700; letter-spacing: 2px; }" +
        ".ticket-title { font-size: 12px; letter-spacing: 1.5px; opacity: .7; text-transform: uppercase; }" +
        ".pnr-block { font-size: 13px; opacity: .8; } .pnr { font-weight: 700; font-size: 15px; }" +
        ".status-bar { padding: 8px 32px; background: #f8f9fa; }" +
        ".status-badge { font-size: 11px; font-weight: 700; padding: 3px 10px; border-radius: 3px; letter-spacing: 1px; }" +
        ".status-booked { background: #d1fae5; color: #065f46; }" +
        ".status-cancelled { background: #fee2e2; color: #991b1b; }" +
        ".ticket-body { display: flex; }" +
        ".ticket-main { flex: 1; padding: 24px 32px; }" +
        ".ticket-sidebar { width: 160px; border-left: 1px dashed #e2e8f0; display: flex;" +
        "  align-items: center; justify-content: center; padding: 24px 16px; }" +
        ".qr-wrapper { text-align: center; } .qr-code { width: 120px; height: 120px; }" +
        ".qr-label { font-size: 10px; color: #94a3b8; margin-top: 8px; letter-spacing: 1px; }" +
        ".route-banner { display: flex; align-items: center; gap: 12px; margin-bottom: 20px; }" +
        ".city { font-size: 22px; font-weight: 700; color: #0a2342; }" +
        ".arrow-line { flex: 1; height: 2px; background: #e2e8f0; position: relative; }" +
        ".arrow::after { content: ''; position: absolute; right: -1px; top: -4px;" +
        "  border: 5px solid transparent; border-left-color: #94a3b8; }" +
        ".details-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px 24px; margin-bottom: 20px; }" +
        ".label { font-size: 10px; color: #94a3b8; letter-spacing: 1px; text-transform: uppercase; }" +
        ".value { font-size: 14px; font-weight: 600; color: #1e293b; margin-top: 2px; }" +
        ".passengers { border-top: 1px solid #f1f5f9; padding-top: 16px; }" +
        ".p-title { font-size: 11px; color: #94a3b8; letter-spacing: 1px; text-transform: uppercase; margin-bottom: 10px; }" +
        ".passenger-row { display: flex; gap: 24px; font-size: 13px; padding: 6px 0; border-bottom: 1px solid #f8fafc; }" +
        ".passenger-row span:first-child { font-weight: 600; flex: 1; }" +
        ".footer { background: #f8f9fa; padding: 16px 32px; display: flex;" +
        "  justify-content: space-between; align-items: center; border-top: 1px dashed #e2e8f0; }" +
        ".total-label { font-size: 11px; color: #94a3b8; }" +
        ".total-amount { font-size: 22px; font-weight: 700; color: #0a2342; }" +
        ".fare-breakdown { font-size: 11px; color: #64748b; margin-top: 2px; }" +
        ".booking-id-footer { font-size: 11px; color: #94a3b8; }" +
        ".print-btn { display: block; width: 100%; margin-top: 16px; padding: 12px;" +
        "  background: #0a2342; color: #fff; border: none; border-radius: 6px;" +
        "  font-size: 14px; font-weight: 600; cursor: pointer; letter-spacing: .5px; }" +
        ".print-btn:hover { background: #0d2d55; }" +
        "@media print { .print-btn { display: none; } body { background: #fff; padding: 0; }" +
        "  .ticket { box-shadow: none; } }";

    /** Minimal CSS safe for openhtmltopdf PDF rendering (no flexbox, no grid). */
    private static final String PDF_CSS =
        "* { margin: 0; padding: 0; box-sizing: border-box; }" +
        "body { font-family: Helvetica, Arial, sans-serif; font-size: 10pt; color: #1e293b; }" +
        ".wrapper { width: 100%; border: 1px solid #cbd5e1; }" +
        ".header { background: #0a2342; color: #ffffff; padding: 16pt 20pt; }" +
        ".brand { font-size: 16pt; font-weight: bold; letter-spacing: 2pt; }" +
        ".tagline { font-size: 8pt; opacity: 0.7; margin-top: 2pt; }" +
        ".pnr { font-size: 10pt; margin-top: 6pt; font-weight: bold; }" +
        ".status-bar { padding: 6pt 20pt; background: #f8f9fa; border-bottom: 1px solid #e2e8f0; }" +
        ".badge { font-size: 8pt; font-weight: bold; padding: 2pt 8pt; }" +
        ".badge-ok { color: #065f46; background: #d1fae5; }" +
        ".badge-cancel { color: #991b1b; background: #fee2e2; }" +
        ".route { padding: 12pt 20pt; display: table; width: 100%; background: #f8fafc; border-bottom: 1px solid #e2e8f0; }" +
        ".city { display: table-cell; font-size: 16pt; font-weight: bold; color: #0a2342; width: 40%; }" +
        ".arrow { display: table-cell; font-size: 20pt; color: #94a3b8; text-align: center; vertical-align: middle; }" +
        "table.details { width: 100%; border-collapse: collapse; padding: 0 20pt; margin: 12pt 20pt; width: calc(100% - 40pt); }" +
        "table.details td { padding: 4pt 6pt; font-size: 9pt; border-bottom: 1px solid #f1f5f9; }" +
        "table.details td.k { color: #94a3b8; width: 35%; text-transform: uppercase; font-size: 8pt; }" +
        "table.details td.v { font-weight: bold; }" +
        ".p-section { margin: 0 20pt 12pt; }" +
        ".p-title { font-size: 8pt; color: #94a3b8; letter-spacing: 1pt; text-transform: uppercase; margin-bottom: 6pt; }" +
        "table.passengers { width: 100%; border-collapse: collapse; }" +
        "table.passengers th, table.passengers td { padding: 4pt 6pt; font-size: 9pt; border: 1px solid #e2e8f0; }" +
        "table.passengers th { background: #f1f5f9; font-weight: bold; text-align: left; }" +
        ".footer { background: #f8f9fa; padding: 10pt 20pt; display: table; width: 100%; border-top: 2px dashed #e2e8f0; }" +
        ".fare { display: table-cell; vertical-align: middle; }" +
        ".bid { display: table-cell; vertical-align: middle; text-align: right; color: #94a3b8; font-size: 8pt; }" +
        ".total { font-size: 13pt; font-weight: bold; color: #0a2342; }" +
        ".breakdown { font-size: 8pt; color: #64748b; margin-top: 2pt; }";
}
