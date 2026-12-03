import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * TicketService — PNR generation, ticket printing, HTML ticket, PNR lookup.
 */
public class TicketService {

    private static final Random RANDOM = new Random();

    // ── PNR Generation ────────────────────────────────────────────────

    /**
     * Generates a PNR in the format PNR-YYYYMMDD-NNNNN from a journey date string.
     * @param date YYYY-MM-DD
     */
    public static String generatePNR(String date) {
        String compact = (date == null || date.length() < 10) ?
                ConsoleUtils.getCurrentDate().replace("-", "") :
                date.replace("-", "");
        return "PNR-" + compact + "-" + (10000 + RANDOM.nextInt(90000));
    }

    /**
     * Derives a deterministic PNR from an existing booking ID (for legacy migration).
     */
    public static String generatePNRFromId(String bookingId) {
        String today = ConsoleUtils.getCurrentDate().replace("-", "");
        // Use last 5 chars of bookingId as suffix if numeric, else random
        String suffix;
        try {
            String digits = bookingId.replaceAll("[^0-9]", "");
            suffix = digits.isEmpty() ? String.valueOf(10000 + RANDOM.nextInt(90000))
                                      : String.format("%05d", Integer.parseInt(digits) % 100000);
        } catch (Exception e) {
            suffix = String.valueOf(10000 + RANDOM.nextInt(90000));
        }
        return "PNR-" + today + "-" + suffix;
    }

    /** Returns true if the PNR has the correct format. */
    public static boolean isPNRValid(String pnr) {
        return ValidationUtils.isValidPNR(pnr);
    }

    // ── Ticket Search ─────────────────────────────────────────────────

    /** Returns the first booking matching the given PNR, or null. */
    public static Booking findBookingByPNR(String pnr, List<Booking> bookings) {
        if (pnr == null || bookings == null) return null;
        for (Booking bk : bookings) {
            if (pnr.equalsIgnoreCase(bk.pnr)) return bk;
        }
        return null;
    }

    // ── Cancellation Eligibility ──────────────────────────────────────

    public static boolean canCancelBooking(Booking booking) {
        if (booking == null) return false;
        return "BOOKED".equals(booking.status)
                && ("SUCCESSFUL".equals(booking.paymentStatus)
                    || "PENDING".equals(booking.paymentStatus));
    }

    public static boolean canCancelBookingWithTemporalCheck(Booking booking, Bus bus) {
        if (!canCancelBooking(booking)) return false;
        if (bus != null) {
            TemporalAuthorizationService.AuthResult res = TemporalAuthorizationService.isCancellationAuthorized(booking.date, bus.depTime);
            return res.isAuthorized;
        }
        return true;
    }

    // ── Cancellation Reference ────────────────────────────────────────

    public static String generateCancellationRef() {
        return "CXL-" + (10000 + RANDOM.nextInt(90000));
    }

    // ── Console Ticket Print ──────────────────────────────────────────

    /**
     * Prints a full styled ticket receipt to console.
     * @param booking  the booking record
     * @param bus      the associated bus
     * @param userPhone passenger's registered phone number
     */
    public static void printTicketToConsole(Booking booking, Bus bus, String userPhone) {
        double base = booking.farePaid / 1.05;
        double gst  = booking.farePaid - base;

        System.out.println(Color.CYAN
                + "╔══════════════════════════════════════════════════════════╗");
        System.out.println("║" + Color.BOLD + Color.YELLOW
                + "              AEROLINE TRAVELS — E-TICKET                "
                + Color.RESET + Color.CYAN + "║");
        System.out.println("╠══════════════════════════════════════════════════════════╣");
        System.out.println("║ " + Color.WHITE + String.format("%-56s", "PNR         : " + booking.pnr)      + Color.CYAN + " ║");
        System.out.println("║ " + Color.WHITE + String.format("%-56s", "Booking ID  : " + booking.bookingId) + Color.CYAN + " ║");
        System.out.println("║ " + Color.WHITE + String.format("%-56s", "Status      : " + booking.status)   + Color.CYAN + " ║");
        System.out.println("║ " + Color.WHITE + String.format("%-56s", "Payment     : " + booking.paymentStatus) + Color.CYAN + " ║");
        System.out.println("║ " + Color.WHITE + String.format("%-56s", "Pay Ref     : " + booking.paymentRef)    + Color.CYAN + " ║");
        System.out.println("╠══════════════════════════════════════════════════════════╣");
        System.out.println("║ " + Color.LIGHT_CYAN + String.format("%-56s", "Bus         : " + bus.busName + " (" + bus.busId + ")")  + Color.CYAN + " ║");
        System.out.println("║ " + Color.LIGHT_CYAN + String.format("%-56s", "Type        : " + bus.busType)      + Color.CYAN + " ║");
        System.out.println("║ " + Color.LIGHT_CYAN + String.format("%-56s", "Route       : " + bus.source + " → " + bus.destination) + Color.CYAN + " ║");
        System.out.println("║ " + Color.LIGHT_CYAN + String.format("%-56s", "Date        : " + booking.date)     + Color.CYAN + " ║");
        System.out.println("║ " + Color.LIGHT_CYAN + String.format("%-56s", "Departure   : " + bus.depTime)      + Color.CYAN + " ║");
        System.out.println("║ " + Color.LIGHT_CYAN + String.format("%-56s", "Arrival     : " + bus.arrTime)      + Color.CYAN + " ║");
        System.out.println("╠══════════════════════════════════════════════════════════╣");

        // Seats
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < booking.seatNumbers.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(booking.seatNumbers.get(i));
        }
        System.out.println("║ " + Color.WHITE + String.format("%-56s", "Seats       : " + sb) + Color.CYAN + " ║");
        System.out.println("╠══════════════════════════════════════════════════════════╣");
        System.out.println("║ " + Color.BOLD + Color.CYAN + String.format("%-56s", "PASSENGER MANIFEST") + Color.CYAN + " ║");

        for (int i = 0; i < booking.passengers.size(); i++) {
            Passenger p = booking.passengers.get(i);
            String seat = i < booking.seatNumbers.size() ? String.valueOf(booking.seatNumbers.get(i)) : "?";
            String info = "  Seat " + seat + ": " + p.name + " (" + p.age + " yrs, " + p.gender + ")";
            System.out.println("║ " + Color.WHITE + String.format("%-56s", info) + Color.CYAN + " ║");
        }

        // Contact
        System.out.println("╠══════════════════════════════════════════════════════════╣");
        System.out.println("║ " + Color.WHITE + String.format("%-56s", "Contact     : " + userPhone) + Color.CYAN + " ║");
        System.out.println("╠══════════════════════════════════════════════════════════╣");

        // Fare breakdown
        System.out.println("║ " + Color.WHITE + String.format("%-56s", String.format("Base Fare   : Rs. %.2f", base)) + Color.CYAN + " ║");
        System.out.println("║ " + Color.WHITE + String.format("%-56s", String.format("GST (5%%)    : Rs. %.2f", gst))  + Color.CYAN + " ║");
        System.out.println("║ " + Color.GREEN + String.format("%-56s", String.format("TOTAL PAID  : Rs. %.2f", booking.farePaid)) + Color.CYAN + " ║");
        System.out.println("╠══════════════════════════════════════════════════════════╣");
        System.out.println("║ " + Color.BRIGHT_BLACK + String.format("%-56s", "Issued      : " + booking.timestamp) + Color.CYAN + " ║");
        System.out.println("╚══════════════════════════════════════════════════════════╝" + Color.RESET);
    }

    // ── HTML Ticket Generation ────────────────────────────────────────

    public static void generateHtmlTicket(Booking booking, Bus bus) {
        File dir = new File("tickets");
        if (!dir.exists()) dir.mkdirs();

        String filename = "tickets/ticket_" + booking.bookingId + ".html";
        double base = booking.farePaid / 1.05;
        double gst  = booking.farePaid - base;

        // Build QR payload
        StringBuilder qrData = new StringBuilder();
        qrData.append("AEROLINE TRAVELS\n")
              .append("PNR: ").append(booking.pnr).append("\n")
              .append("Booking: ").append(booking.bookingId).append("\n")
              .append("Status: ").append(booking.status).append("\n")
              .append("Bus: ").append(bus.busName).append(" (").append(bus.busType).append(")\n")
              .append("Route: ").append(bus.source).append(" -> ").append(bus.destination).append("\n")
              .append("Date: ").append(booking.date).append(" | Dep: ").append(bus.depTime).append("\n")
              .append("Seats: ");
        for (int i = 0; i < booking.seatNumbers.size(); i++) {
            if (i > 0) qrData.append(", ");
            qrData.append(booking.seatNumbers.get(i));
        }
        qrData.append("\nFare: Rs. ").append(String.format(Locale.US, "%.2f", booking.farePaid));
        String qrUrl = "https://api.qrserver.com/v1/create-qr-code/?size=130x130&color=0072ff&data="
                + ConsoleUtils.urlEncode(qrData.toString());

        // Passenger rows HTML
        StringBuilder passengerRows = new StringBuilder();
        for (int i = 0; i < booking.passengers.size(); i++) {
            Passenger p = booking.passengers.get(i);
            String seat = i < booking.seatNumbers.size() ? String.valueOf(booking.seatNumbers.get(i)) : "?";
            passengerRows.append("<div class=\"p-row\">")
                .append("<span>Seat ").append(seat).append(": <strong>").append(htmlEnc(p.name)).append("</strong></span>")
                .append("<span>").append(p.age).append(" yrs | ").append(p.gender).append("</span>")
                .append("</div>\n");
        }

        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(filename, false), StandardCharsets.UTF_8))) {
            out.println("<!DOCTYPE html>");
            out.println("<html lang=\"en\"><head><meta charset=\"UTF-8\">");
            out.println("<title>E-Ticket " + htmlEnc(booking.pnr) + "</title>");
            out.println("<link href=\"https://fonts.googleapis.com/css2?family=Outfit:wght@300;400;600;800&display=swap\" rel=\"stylesheet\">");
            out.println("<style>");
            out.println("body{font-family:'Outfit',sans-serif;background:#0b0f19;color:#fff;margin:0;padding:40px;display:flex;justify-content:center;align-items:center;min-height:100vh;}");
            out.println(".ticket-wrapper{display:flex;flex-direction:column;align-items:center;}");
            out.println(".ticket{background:linear-gradient(135deg,#161f33 0%,#0d1321 100%);border-radius:20px;box-shadow:0 20px 40px rgba(0,0,0,.5);width:720px;overflow:hidden;border:1px solid rgba(255,255,255,.05);}");
            out.println(".header{background:linear-gradient(90deg,#00c6ff,#0072ff);padding:30px;display:flex;justify-content:space-between;align-items:center;}");
            out.println(".logo{font-size:24px;font-weight:800;letter-spacing:2px;}.logo span{color:#ffd700;}");
            out.println(".pnr-badge{background:rgba(255,255,255,.2);padding:8px 14px;border-radius:30px;font-size:13px;font-weight:700;letter-spacing:1px;}");
            out.println(".ticket-body{display:flex;gap:30px;padding:40px;border-bottom:1px solid rgba(255,255,255,.05);}");
            out.println(".ticket-main{flex:1;}");
            out.println(".ticket-sidebar{width:170px;display:flex;flex-direction:column;align-items:center;border-left:1px dashed rgba(255,255,255,.1);padding-left:30px;}");
            out.println(".route{display:flex;justify-content:space-between;align-items:center;margin-bottom:30px;}");
            out.println(".city{font-size:26px;font-weight:800;}.arrow{font-size:24px;color:#00c6ff;}");
            out.println(".details-grid{display:grid;grid-template-columns:repeat(2,1fr);gap:20px;margin-bottom:20px;border-bottom:1px solid rgba(255,255,255,.05);padding-bottom:20px;}");
            out.println(".label{font-size:11px;text-transform:uppercase;color:#8f9cae;letter-spacing:1px;margin-bottom:4px;}");
            out.println(".value{font-size:14px;font-weight:600;}");
            out.println(".pnr-box{background:rgba(0,198,255,.08);border:1px solid rgba(0,198,255,.2);border-radius:10px;padding:12px;margin-bottom:20px;}");
            out.println(".pnr-label{font-size:11px;text-transform:uppercase;color:#00c6ff;letter-spacing:2px;}");
            out.println(".pnr-value{font-size:18px;font-weight:800;color:#fff;letter-spacing:1px;}");
            out.println(".passengers{background:rgba(255,255,255,.02);border:1px solid rgba(255,255,255,.05);border-radius:12px;padding:18px;}");
            out.println(".p-title{font-size:13px;font-weight:800;text-transform:uppercase;color:#00c6ff;margin-bottom:12px;border-bottom:1px solid rgba(0,198,255,.2);padding-bottom:6px;}");
            out.println(".p-row{display:flex;justify-content:space-between;margin-bottom:8px;font-size:13px;}");
            out.println(".qr-wrapper{background:rgba(255,255,255,.03);border:1px solid rgba(255,255,255,.05);border-radius:16px;padding:16px;width:100%;box-sizing:border-box;}");
            out.println(".qr-code{width:130px;height:130px;border:4px solid #fff;border-radius:8px;background:#fff;}");
            out.println(".qr-label{font-size:10px;text-transform:uppercase;color:#00c6ff;letter-spacing:1.5px;margin-top:12px;text-align:center;font-weight:800;}");
            out.println(".footer{background:#090d16;padding:30px 40px;display:flex;justify-content:space-between;align-items:center;}");
            out.println(".fare-info{display:flex;flex-direction:column;}");
            out.println(".total-label{font-size:12px;text-transform:uppercase;color:#8f9cae;}");
            out.println(".total-amount{font-size:26px;font-weight:800;color:#00ff88;}");
            out.println(".fare-breakdown{font-size:12px;color:#8f9cae;margin-top:4px;}");
            out.println(".barcode{width:150px;height:45px;background:repeating-linear-gradient(90deg,#fff 0,#fff 2px,transparent 2px,transparent 6px);opacity:.8;}");
            out.println(".print-btn{background:#0072ff;border:none;color:#fff;padding:12px 24px;font-family:'Outfit',sans-serif;font-weight:600;border-radius:8px;cursor:pointer;margin-top:20px;display:block;width:100%;text-align:center;}");
            out.println("@media print{.print-btn{display:none;}body{padding:0;background:#fff;color:#000;}.ticket{box-shadow:none;border:1px solid #ccc;background:#fff;width:100%;}}");
            out.println("</style></head><body>");
            out.println("<div class=\"ticket-wrapper\"><div class=\"ticket\">");

            // Header
            out.println("<div class=\"header\">");
            out.println("<div class=\"logo\">AEROLINE<span>TRAVELS</span></div>");
            out.println("<div class=\"pnr-badge\">" + htmlEnc(booking.status) + " | " + htmlEnc(booking.paymentStatus) + "</div>");
            out.println("</div>");

            // Body
            out.println("<div class=\"ticket-body\"><div class=\"ticket-main\">");

            // PNR box
            out.println("<div class=\"pnr-box\">");
            out.println("<div class=\"pnr-label\">Passenger Name Record (PNR)</div>");
            out.println("<div class=\"pnr-value\">" + htmlEnc(booking.pnr) + "</div>");
            out.println("</div>");

            // Route
            out.println("<div class=\"route\">");
            out.println("<div><div class=\"label\">Origin</div><div class=\"city\">" + htmlEnc(bus.source) + "</div></div>");
            out.println("<div class=\"arrow\">➝</div>");
            out.println("<div style=\"text-align:right\"><div class=\"label\">Destination</div><div class=\"city\">" + htmlEnc(bus.destination) + "</div></div>");
            out.println("</div>");

            // Details grid
            out.println("<div class=\"details-grid\">");
            out.println("<div><div class=\"label\">Booking ID</div><div class=\"value\">" + htmlEnc(booking.bookingId) + "</div></div>");
            out.println("<div><div class=\"label\">Travel Date</div><div class=\"value\">" + htmlEnc(booking.date) + " | " + htmlEnc(bus.depTime) + "</div></div>");
            out.println("<div><div class=\"label\">Bus Service</div><div class=\"value\">" + htmlEnc(bus.busName) + " (" + htmlEnc(bus.busType) + ")</div></div>");

            // Seats
            StringBuilder seatStr = new StringBuilder();
            for (int i = 0; i < booking.seatNumbers.size(); i++) {
                if (i > 0) seatStr.append(", ");
                seatStr.append(booking.seatNumbers.get(i));
            }
            out.println("<div><div class=\"label\">Seats</div><div class=\"value\">" + htmlEnc(seatStr.toString()) + "</div></div>");
            out.println("<div><div class=\"label\">Arrival</div><div class=\"value\">" + htmlEnc(bus.arrTime) + "</div></div>");
            out.println("<div><div class=\"label\">Payment Ref</div><div class=\"value\">" + htmlEnc(booking.paymentRef) + "</div></div>");
            out.println("</div>");

            // Passengers
            out.println("<div class=\"passengers\">");
            out.println("<div class=\"p-title\">Passenger Manifest</div>");
            out.println(passengerRows);
            out.println("</div>");
            out.println("</div>"); // ticket-main

            // Sidebar / QR
            out.println("<div class=\"ticket-sidebar\"><div class=\"qr-wrapper\">");
            out.println("<img class=\"qr-code\" src=\"" + qrUrl + "\" alt=\"QR\">");
            out.println("<div class=\"qr-label\">Security Pass</div>");
            out.println("</div></div>");
            out.println("</div>"); // ticket-body

            // Footer
            out.println("<div class=\"footer\">");
            out.println("<div class=\"fare-info\">");
            out.println("<div class=\"total-label\">Total Paid</div>");
            out.println("<div class=\"total-amount\">Rs. " + String.format(Locale.US, "%.2f", booking.farePaid) + "</div>");
            out.println("<div class=\"fare-breakdown\">Base: Rs. " + String.format(Locale.US, "%.2f", base)
                    + " + GST 5%%: Rs. " + String.format(Locale.US, "%.2f", gst) + "</div>");
            out.println("</div>");
            out.println("<div class=\"barcode\"></div>");
            out.println("</div>"); // footer

            out.println("</div>"); // ticket
            out.println("<button class=\"print-btn\" onclick=\"window.print()\">Print E-Ticket as PDF</button>");
            out.println("</div>"); // ticket-wrapper
            out.println("</body></html>");
        } catch (IOException ignored) {}
    }

    // ── Helper ────────────────────────────────────────────────────────

    private static String htmlEnc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
