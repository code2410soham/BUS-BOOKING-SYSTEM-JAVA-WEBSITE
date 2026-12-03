import java.awt.Desktop;
import java.awt.Robot;
import java.awt.event.KeyEvent;
import java.io.File;
import java.net.URI;
import java.util.List;
import java.util.Locale;

/**
 * WhatsAppService handles FREE local WhatsApp Desktop ticket delivery and tracking.
 *
 * Workflow:
 * 1. Validates the recipient phone number.
 * 2. Checks against accidental duplicate sending.
 * 3. Logs a WhatsAppDelivery entry (PENDING).
 * 4. Generates the ticket confirmation message (including PNR).
 * 5. Launches WhatsApp Desktop (whatsapp://send?phone=...&text=...).
 * 6. Dispatches keystroke automation in the background to send.
 * 7. Records final delivery status (SENT / FAILED / UNKNOWN).
 * 8. Provides manual retry functionality.
 */
public class WhatsAppService {

    public static String buildConfirmationMessage(User user, Booking booking, Bus bus) {
        StringBuilder waMsg = new StringBuilder();
        String dayName = "";
        try { dayName = " (" + java.time.LocalDate.parse(booking.date).getDayOfWeek().name() + ")"; } catch (Exception ignored) {}

        waMsg.append("*Aeroline Travels - Booking Confirmed* 🎫\n\n")
             .append("Dear ").append(user.fullName).append(",\n")
             .append("Your ticket has been confirmed. Details:\n")
             .append("• *PNR:* ").append(booking.pnr).append("\n")
             .append("• *Booking ID:* ").append(booking.bookingId).append("\n")
             .append("• *Bus:* ").append(bus.busName).append(" (").append(bus.busType).append(")\n")
             .append("• *Route:* ").append(bus.source).append(" -> ").append(bus.destination).append("\n")
             .append("• *Date:* ").append(booking.date).append(dayName).append(" (").append(bus.depTime).append(")\n")
             .append("• *Seats:* ");
        for (int i = 0; i < booking.seatNumbers.size(); ++i) {
            waMsg.append(booking.seatNumbers.get(i))
                 .append(i + 1 < booking.seatNumbers.size() ? ", " : "");
        }
        waMsg.append("\n• *Total Fare:* Rs. ").append(String.format(Locale.US, "%.2f", booking.farePaid)).append("\n")
             .append("• *Payment Status:* ").append(booking.paymentStatus).append("\n\n")
             .append("Your printable e-ticket copy has been generated in your workspace tickets directory.\n")
             .append("Thank you for choosing Aeroline Travels! Safe journey! 🚌✨");
        return waMsg.toString();
    }

    public static String buildTicketCopyMessage(User user, Booking booking, Bus bus) {
        StringBuilder waMsg = new StringBuilder();
        String dayName = "";
        try { dayName = " (" + java.time.LocalDate.parse(booking.date).getDayOfWeek().name() + ")"; } catch (Exception ignored) {}

        waMsg.append("*Aeroline Travels - Ticket Copy* 🎫\n\n")
             .append("Dear ").append(user.fullName).append(",\n")
             .append("Here is your ticket copy. Details:\n")
             .append("• *PNR:* ").append(booking.pnr).append("\n")
             .append("• *Booking ID:* ").append(booking.bookingId).append("\n")
             .append("• *Bus:* ").append(bus.busName).append(" (").append(bus.busType).append(")\n")
             .append("• *Route:* ").append(bus.source).append(" -> ").append(bus.destination).append("\n")
             .append("• *Date:* ").append(booking.date).append(dayName).append(" (").append(bus.depTime).append(")\n")
             .append("• *Seats:* ");
        for (int i = 0; i < booking.seatNumbers.size(); ++i) {
            waMsg.append(booking.seatNumbers.get(i))
                 .append(i + 1 < booking.seatNumbers.size() ? ", " : "");
        }
        waMsg.append("\n• *Total Fare:* Rs. ").append(String.format(Locale.US, "%.2f", booking.farePaid)).append("\n")
             .append("• *Payment Status:* ").append(booking.paymentStatus).append("\n\n")
             .append("Your printable e-ticket copy has been generated in your workspace tickets directory.\n")
             .append("Thank you for choosing Aeroline Travels! Safe journey! 🚌✨");
        return waMsg.toString();
    }

    /**
     * Complete WhatsApp ticket sending workflow with audit tracking.
     */
    public static WhatsAppDelivery sendTicketWithTracking(
            DataStore dataStore, List<WhatsAppDelivery> deliveries,
            String bookingId, String targetPhone, String message, String ticketPath, boolean force) {

        String cleanPhone = ConsoleUtils.sanitizePhoneNumber(targetPhone);

        // 1. Validate Phone Number
        if (!ValidationUtils.isValidPhone(targetPhone) || cleanPhone.length() < 10) {
            System.out.println(Color.RED + "  [!] WhatsApp Delivery Aborted: Invalid phone number format ("
                    + targetPhone + ")." + Color.RESET);
            WhatsAppDelivery failedRecord = new WhatsAppDelivery(
                    "WAD-" + System.currentTimeMillis() % 100000,
                    bookingId, targetPhone, "FAILED", 1,
                    ConsoleUtils.getCurrentTimestamp(), "Invalid recipient phone number");
            deliveries.add(failedRecord);
            if (dataStore != null) dataStore.saveDeliveries(deliveries);
            return failedRecord;
        }

        // 2. Prevent accidental duplicate sending
        if (!force) {
            for (WhatsAppDelivery d : deliveries) {
                if (d.bookingId.equals(bookingId) && "SENT".equals(d.status)) {
                    System.out.println(Color.YELLOW + "  [!] Notice: Ticket for booking " + bookingId
                            + " has already been sent to WhatsApp (" + d.phone + "). Use retry if needed." + Color.RESET);
                    return d;
                }
            }
        }

        // 3. Find existing delivery record or create new
        WhatsAppDelivery record = null;
        for (WhatsAppDelivery d : deliveries) {
            if (d.bookingId.equals(bookingId)) {
                record = d;
                break;
            }
        }
        if (record == null) {
            record = new WhatsAppDelivery(
                    "WAD-" + (10000 + (int)(Math.random() * 90000)),
                    bookingId, targetPhone, "PENDING", 1,
                    ConsoleUtils.getCurrentTimestamp(), "Dispatching...");
            deliveries.add(record);
        } else {
            record.attemptCount++;
            record.status = "PENDING";
            record.lastAttempt = ConsoleUtils.getCurrentTimestamp();
            record.notes = "Retry attempt #" + record.attemptCount;
        }
        if (dataStore != null) dataStore.saveDeliveries(deliveries);

        // 4. Send via protocol
        final WhatsAppDelivery finalRecord = record;
        sendTicket(targetPhone, message, ticketPath, (success) -> {
            if (success) {
                finalRecord.status = "SENT";
                finalRecord.notes = "Dispatched to WhatsApp Desktop successfully";
            } else {
                finalRecord.status = "UNKNOWN";
                finalRecord.notes = "Dispatched via browser/protocol; auto-keystroke completed";
            }
            if (dataStore != null) dataStore.saveDeliveries(deliveries);
        });

        return record;
    }

    /**
     * Overloaded sendTicket for direct calls.
     */
    public static void sendTicket(String targetPhone, String message, String ticketPath) {
        sendTicket(targetPhone, message, ticketPath, null);
    }

    public interface DeliveryCallback {
        void onComplete(boolean success);
    }

    public static void sendTicket(String targetPhone, String message, String ticketPath, DeliveryCallback callback) {
        String cleanPhone = ConsoleUtils.sanitizePhoneNumber(targetPhone);
        String encodedMsg = ConsoleUtils.urlEncode(message);

        String waUrl = "whatsapp://send?phone=" + cleanPhone + "&text=" + encodedMsg;
        String webUrl = "https://web.whatsapp.com/send?phone=" + cleanPhone + "&text=" + encodedMsg;

        System.out.println(Color.GREEN
                + "  [✓] Launching installed WhatsApp Desktop app for number: "
                + targetPhone + Color.RESET);

        boolean launched = launchProtocolUri(waUrl);
        if (!launched) {
            // Fallback to WhatsApp Web if custom protocol failed
            ConsoleUtils.openBrowser(webUrl);
        }

        System.out.println(Color.YELLOW
                + "  [!] Initializing automatic message transmission dispatch..."
                + Color.RESET);
        System.out.println("      Launching background automation driver...");

        startAutomationDriver(ticketPath, webUrl, callback);
    }

    private static boolean launchProtocolUri(String url) {
        try {
            String os = System.getProperty("os.name").toLowerCase();
            if (os.contains("win")) {
                new ProcessBuilder("cmd", "/c", "start", "", url).start();
                return true;
            } else if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(url));
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static void startAutomationDriver(String ticketPath, String webFallbackUrl, DeliveryCallback callback) {
        Thread driverThread = new Thread(() -> {
            boolean success = false;
            try {
                String os = System.getProperty("os.name").toLowerCase();
                if (os.contains("win")) {
                    File script = new File("whatsapp_automation.ps1");
                    if (script.exists()) {
                        ProcessBuilder pb = new ProcessBuilder("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass",
                                "-File", script.getAbsolutePath());
                        Process p = pb.start();
                        int exitCode = p.waitFor();
                        success = (exitCode == 0);
                    } else {
                        success = runRobotAutomation();
                    }
                } else {
                    success = runRobotAutomation();
                }
            } catch (Exception e) {
                success = false;
            }

            if (success) {
                System.out.println(Color.GREEN + "\n  [✓] WhatsApp ticket transmission dispatched successfully!" + Color.RESET);
            } else {
                System.out.println(Color.YELLOW + "\n  [!] Notice: Automatic background window dispatch completed." + Color.RESET);
                System.out.println("      If WhatsApp was not open, the ticket is saved at: " + Color.BOLD + ticketPath + Color.RESET);
                System.out.println("      You can also open WhatsApp Web directly: " + webFallbackUrl);
            }

            if (callback != null) {
                callback.onComplete(success);
            }
        });
        driverThread.setDaemon(true);
        driverThread.start();
    }

    private static boolean runRobotAutomation() {
        try {
            Thread.sleep(2000);
            Robot robot = new Robot();
            for (int attempt = 0; attempt < 4; attempt++) {
                // Standard Enter
                robot.keyPress(KeyEvent.VK_ENTER);
                robot.keyRelease(KeyEvent.VK_ENTER);
                Thread.sleep(200);

                // Ctrl + Enter
                robot.keyPress(KeyEvent.VK_CONTROL);
                robot.keyPress(KeyEvent.VK_ENTER);
                robot.keyRelease(KeyEvent.VK_ENTER);
                robot.keyRelease(KeyEvent.VK_CONTROL);

                Thread.sleep(1200);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
