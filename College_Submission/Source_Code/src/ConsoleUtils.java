import java.awt.Desktop;
import java.awt.Robot;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Scanner;

public class ConsoleUtils {
    private static final Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8);

    public static void enableVirtualTerminal() {
        // Modern Windows 10/11 supports ANSI escape codes in Windows Terminal & conhost.
        // On Windows with JNI, Virtual Terminal processing can be turned on,
        // or cmd /c chcp 65001 can set console output to UTF-8.
        if (System.getProperty("os.name").toLowerCase().contains("win")) {
            try {
                new ProcessBuilder("cmd", "/c", "chcp 65001 > nul").inheritIO().start().waitFor();
            } catch (Exception ignored) {
            }
        }
    }

    public static void clearScreen() {
        try {
            if (System.getProperty("os.name").toLowerCase().contains("win")) {
                new ProcessBuilder("cmd", "/c", "cls").inheritIO().start().waitFor();
            } else {
                System.out.print("\033[H\033[2J");
                System.out.flush();
            }
        } catch (Exception e) {
            System.out.print("\033[H\033[2J");
            System.out.flush();
        }
    }

    public static String urlEncode(String value) {
        StringBuilder escaped = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.' || c == '~') {
                escaped.append(c);
            } else {
                escaped.append(String.format("%%%02X", unsignedChar(c)));
            }
        }
        return escaped.toString();
    }

    private static int unsignedChar(char c) {
        return ((int) c) & 0xFF;
    }

    public static void openBrowser(String url) {
        try {
            if (url.contains("://")) {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(new URI(url));
                    return;
                }
            } else {
                File file = new File(url).getAbsoluteFile();
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                    Desktop.getDesktop().open(file);
                    return;
                }
            }
        } catch (Exception ignored) {
        }

        // Fallback command execution
        try {
            String os = System.getProperty("os.name").toLowerCase();
            if (os.contains("win")) {
                if (url.contains("://")) {
                    new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
                } else {
                    File file = new File(url).getAbsoluteFile();
                    new ProcessBuilder("cmd", "/c", "start", "", file.getAbsolutePath()).start();
                }
            } else {
                new ProcessBuilder("xdg-open", url).start();
            }
        } catch (Exception ignored) {
        }
    }

    public static void generateHtmlTicket(Booking booking, Bus bus) {
        File dir = new File("tickets");
        if (!dir.exists()) {
            dir.mkdirs();
        }

        String filename = "tickets/ticket_" + booking.bookingId + ".html";
        try (FileWriter file = new FileWriter(filename, StandardCharsets.UTF_8)) {
            // Dynamically build QR Code verification payload
            StringBuilder qrData = new StringBuilder();
            qrData.append("AEROLINE TRAVELS BOARDING PASS\n")
                  .append("Booking Ref: ").append(booking.bookingId).append("\n")
                  .append("Status: ").append(booking.status).append("\n")
                  .append("Bus: ").append(bus.busName).append(" (").append(bus.busType).append(")\n")
                  .append("Route: ").append(bus.source).append(" -> ").append(bus.destination).append("\n")
                  .append("Date & Time: ").append(booking.date).append(" | ").append(bus.depTime).append("\n")
                  .append("Seats: ");
            for (int i = 0; i < booking.seatNumbers.size(); ++i) {
                qrData.append(booking.seatNumbers.get(i))
                      .append(i + 1 < booking.seatNumbers.size() ? ", " : "");
            }
            qrData.append("\nPassengers:\n");
            for (int i = 0; i < booking.passengers.size(); ++i) {
                Passenger p = booking.passengers.get(i);
                qrData.append("- ").append(p.name).append(" (")
                      .append(p.age).append(" | ").append(p.gender).append(")\n");
            }
            qrData.append("Fare Paid: Rs. ").append(String.format(Locale.US, "%.2f", booking.farePaid));
            String encodedQr = urlEncode(qrData.toString());
            String qrUrl = "https://api.qrserver.com/v1/create-qr-code/?size=130x130&color=0072ff&data=" + encodedQr;

            file.write("<!DOCTYPE html>\n");
            file.write("<html lang=\"en\">\n");
            file.write("<head>\n");
            file.write("    <meta charset=\"UTF-8\">\n");
            file.write("    <title>E-Ticket - " + booking.bookingId + "</title>\n");
            file.write("    <link href=\"https://fonts.googleapis.com/css2?family=Outfit:wght@300;400;600;800&display=swap\" rel=\"stylesheet\">\n");
            file.write("    <style>\n");
            file.write("        body { font-family: 'Outfit', sans-serif; background: #0b0f19; color: #fff; margin: 0; padding: 40px; display: flex; justify-content: center; align-items: center; min-height: 100vh; }\n");
            file.write("        .ticket-wrapper { display: flex; flex-direction: column; align-items: center; }\n");
            file.write("        .ticket { background: linear-gradient(135deg, #161f33 0%, #0d1321 100%); border-radius: 20px; box-shadow: 0 20px 40px rgba(0,0,0,0.5); width: 720px; overflow: hidden; border: 1px solid rgba(255,255,255,0.05); position: relative; }\n");
            file.write("        .header { background: linear-gradient(90deg, #00c6ff 0%, #0072ff 100%); padding: 30px; display: flex; justify-content: space-between; align-items: center; border-bottom: 2px dashed rgba(255,255,255,0.1); }\n");
            file.write("        .logo { font-size: 24px; font-weight: 800; letter-spacing: 2px; color: #fff; }\n");
            file.write("        .logo span { color: #ffd700; }\n");
            file.write("        .badge { background: rgba(255,255,255,0.2); padding: 6px 12px; border-radius: 30px; font-size: 12px; font-weight: 600; letter-spacing: 1px; text-transform: uppercase; }\n");
            file.write("        .ticket-body { display: flex; gap: 30px; padding: 40px; border-bottom: 1px solid rgba(255,255,255,0.05); }\n");
            file.write("        .ticket-main { flex: 1; }\n");
            file.write("        .ticket-sidebar { width: 170px; display: flex; flex-direction: column; align-items: center; justify-content: flex-start; border-left: 1px dashed rgba(255,255,255,0.1); padding-left: 30px; }\n");
            file.write("        .route { display: flex; justify-content: space-between; align-items: center; margin-bottom: 30px; }\n");
            file.write("        .city { font-size: 26px; font-weight: 800; color: #fff; }\n");
            file.write("        .arrow { font-size: 24px; color: #00c6ff; }\n");
            file.write("        .details-grid { display: grid; grid-template-columns: repeat(2, 1fr); gap: 20px; margin-bottom: 30px; border-bottom: 1px solid rgba(255,255,255,0.05); padding-bottom: 24px; }\n");
            file.write("        .label { font-size: 11px; text-transform: uppercase; color: #8f9cae; letter-spacing: 1px; margin-bottom: 4px; }\n");
            file.write("        .value { font-size: 15px; font-weight: 600; color: #fff; }\n");
            file.write("        .passengers { background: rgba(255,255,255,0.02); border: 1px solid rgba(255,255,255,0.05); border-radius: 12px; padding: 18px; }\n");
            file.write("        .p-title { font-size: 13px; font-weight: 800; text-transform: uppercase; color: #00c6ff; margin-bottom: 12px; border-bottom: 1px solid rgba(0,198,255,0.2); padding-bottom: 6px; }\n");
            file.write("        .p-row { display: flex; justify-content: space-between; margin-bottom: 8px; font-size: 13px; }\n");
            file.write("        .p-row:last-child { margin-bottom: 0; }\n");
            file.write("        .qr-wrapper { display: flex; flex-direction: column; align-items: center; background: rgba(255, 255, 255, 0.03); border: 1px solid rgba(255, 255, 255, 0.05); border-radius: 16px; padding: 16px; width: 100%; box-sizing: border-box; }\n");
            file.write("        .qr-code { width: 130px; height: 130px; border: 4px solid #fff; border-radius: 8px; background: #fff; }\n");
            file.write("        .qr-label { font-size: 10px; text-transform: uppercase; color: #00c6ff; letter-spacing: 1.5px; margin-top: 12px; font-weight: 800; text-align: center; }\n");
            file.write("        .qr-desc { font-size: 9px; color: #8f9cae; margin-top: 4px; text-align: center; line-height: 1.3; }\n");
            file.write("        .footer { background: #090d16; padding: 30px 40px; display: flex; justify-content: space-between; align-items: center; }\n");
            file.write("        .barcode-container { display: flex; flex-direction: column; align-items: flex-end; }\n");
            file.write("        .barcode { width: 150px; height: 45px; background: linear-gradient(90deg, #fff 2px, transparent 2px, transparent 4px, #fff 4px, #fff 7px, transparent 7px, transparent 9px, #fff 9px, #fff 11px, transparent 11px, #fff 15px, transparent 15px); background-size: 20px 100%; filter: invert(1); opacity: 0.8; }\n");
            file.write("        .fare-info { display: flex; flex-direction: column; }\n");
            file.write("        .total-label { font-size: 12px; text-transform: uppercase; color: #8f9cae; }\n");
            file.write("        .total-amount { font-size: 26px; font-weight: 800; color: #00ff88; }\n");
            file.write("        .print-btn { background: #0072ff; border: none; color: #fff; padding: 12px 24px; font-family: 'Outfit', sans-serif; font-weight: 600; border-radius: 8px; cursor: pointer; margin-top: 20px; transition: background 0.3s; display: block; width: 100%; text-align: center; text-decoration: none; }\n");
            file.write("        .print-btn:hover { background: #00c6ff; }\n");
            file.write("        @media print {\n");
            file.write("            .print-btn { display: none; }\n");
            file.write("            body { padding: 0; background: #fff; color: #000; }\n");
            file.write("            .ticket { box-shadow: none; border: 1px solid #ccc; background: #fff; color: #000; width: 100%; }\n");
            file.write("            .value, .city { color: #000; }\n");
            file.write("            .header { background: #eee; border-bottom: 2px dashed #999; }\n");
            file.write("            .footer { background: #fafafa; }\n");
            file.write("            .total-amount { color: #000; }\n");
            file.write("            .ticket-sidebar { border-left: 1px dashed #999; }\n");
            file.write("            .qr-wrapper { background: none; border: none; }\n");
            file.write("            .qr-code { border: 2px solid #000; }\n");
            file.write("            .barcode { filter: none; }\n");
            file.write("        }\n");
            file.write("    </style>\n");
            file.write("</head>\n");
            file.write("<body>\n");
            file.write("    <div class=\"ticket-wrapper\">\n");
            file.write("        <div class=\"ticket\">\n");
            file.write("            <div class=\"header\">\n");
            file.write("                <div class=\"logo\">AEROLINE<span>TRAVELS</span></div>\n");
            file.write("                <div class=\"badge\">" + booking.status + "</div>\n");
            file.write("            </div>\n");
            file.write("            <div class=\"ticket-body\">\n");
            file.write("                <div class=\"ticket-main\">\n");
            file.write("                    <div class=\"route\">\n");
            file.write("                        <div>\n");
            file.write("                            <div class=\"label\">Origin</div>\n");
            file.write("                            <div class=\"city\">" + bus.source + "</div>\n");
            file.write("                        </div>\n");
            file.write("                        <div class=\"arrow\">➝</div>\n");
            file.write("                        <div style=\"text-align: right;\">\n");
            file.write("                            <div class=\"label\">Destination</div>\n");
            file.write("                            <div class=\"city\">" + bus.destination + "</div>\n");
            file.write("                        </div>\n");
            file.write("                    </div>\n");
            file.write("                    <div class=\"details-grid\">\n");
            file.write("                        <div>\n");
            file.write("                            <div class=\"label\">Booking Reference</div>\n");
            file.write("                            <div class=\"value\">" + booking.bookingId + "</div>\n");
            file.write("                        </div>\n");
            file.write("                        <div>\n");
            file.write("                            <div class=\"label\">Travel Date & Time</div>\n");
            file.write("                            <div class=\"value\">" + booking.date + " | " + bus.depTime + "</div>\n");
            file.write("                        </div>\n");
            file.write("                        <div>\n");
            file.write("                            <div class=\"label\">Bus Service</div>\n");
            file.write("                            <div class=\"value\">" + bus.busName + " (" + bus.busType + ")</div>\n");
            file.write("                        </div>\n");
            file.write("                        <div>\n");
            file.write("                            <div class=\"label\">Seats Reserved</div>\n");
            file.write("                            <div class=\"value\">");
            for (int i = 0; i < booking.seatNumbers.size(); ++i) {
                file.write(booking.seatNumbers.get(i) + (i + 1 < booking.seatNumbers.size() ? ", " : ""));
            }
            file.write("</div>\n");
            file.write("                        </div>\n");
            file.write("                    </div>\n");
            file.write("                    <div class=\"passengers\">\n");
            file.write("                        <div class=\"p-title\">Passenger Manifest</div>\n");
            for (int i = 0; i < booking.passengers.size(); ++i) {
                Passenger p = booking.passengers.get(i);
                file.write("                        <div class=\"p-row\">\n");
                file.write("                            <span>Seat " + booking.seatNumbers.get(i) + ": <strong>" + p.name + "</strong></span>\n");
                file.write("                            <span>" + p.age + " Years | " + p.gender + "</span>\n");
                file.write("                        </div>\n");
            }
            file.write("                    </div>\n");
            file.write("                </div>\n");
            file.write("                <div class=\"ticket-sidebar\">\n");
            file.write("                    <div class=\"qr-wrapper\">\n");
            file.write("                        <img class=\"qr-code\" src=\"" + qrUrl + "\" alt=\"Security Boarding QR\">\n");
            file.write("                        <div class=\"qr-label\">Security Pass</div>\n");
            file.write("                        <div class=\"qr-desc\">Scan at gate for digital check-in</div>\n");
            file.write("                    </div>\n");
            file.write("                </div>\n");
            file.write("            </div>\n");
            file.write("            <div class=\"footer\">\n");
            file.write("                <div class=\"fare-info\">\n");
            file.write("                    <div class=\"total-label\">Total Price</div>\n");
            file.write("                    <div class=\"total-amount\">Rs. " + String.format(Locale.US, "%.2f", booking.farePaid) + "</div>\n");
            file.write("                </div>\n");
            file.write("                <div class=\"barcode-container\">\n");
            file.write("                    <div class=\"barcode\"></div>\n");
            file.write("                    <div style=\"font-size: 10px; color: #8f9cae; margin-top: 4px; letter-spacing: 2px;\">" + booking.bookingId + "</div>\n");
            file.write("                </div>\n");
            file.write("            </div>\n");
            file.write("        </div>\n");
            file.write("        <button class=\"print-btn\" onclick=\"window.print()\">Print E-Ticket as PDF</button>\n");
            file.write("    </div>\n");
            file.write("</body>\n");
            file.write("</html>\n");
        } catch (IOException ignored) {
        }
    }

    public static String trim(String str) {
        if (str == null) return "";
        return str.trim();
    }

    public static String toUpper(String str) {
        if (str == null) return "";
        return str.toUpperCase();
    }

    public static String toLower(String str) {
        if (str == null) return "";
        return str.toLowerCase();
    }

    // Levenshtein edit-distance for fuzzy city name matching
    public static int editDistance(String a, String b) {
        int m = a.length();
        int n = b.length();
        int[][] dp = new int[m + 1][n + 1];
        for (int i = 0; i <= m; ++i) {
            dp[i][0] = i;
        }
        for (int j = 0; j <= n; ++j) {
            dp[0][j] = j;
        }
        for (int i = 1; i <= m; ++i) {
            for (int j = 1; j <= n; ++j) {
                if (a.charAt(i - 1) == b.charAt(j - 1)) {
                    dp[i][j] = dp[i - 1][j - 1];
                } else {
                    dp[i][j] = 1 + Math.min(dp[i - 1][j], Math.min(dp[i][j - 1], dp[i - 1][j - 1]));
                }
            }
        }
        return dp[m][n];
    }

    // Returns true if userInput fuzzy-matches cityName
    // Tier 1: exact (case-insensitive)
    // Tier 2: city contains the user's input as substring (or vice versa)
    // Tier 3: edit distance <= 2 (tolerates 2 typos / transpositions)
    public static boolean cityMatches(String cityName, String userInput) {
        String city = toLower(cityName);
        String query = toLower(userInput);
        if (city.equals(query)) return true;
        if (city.contains(query)) return true;
        if (query.contains(city)) return true;
        int dist = editDistance(city, query);
        int threshold = (query.length() <= 6) ? 1 : 2;
        return dist <= threshold;
    }

    public static String sanitizeDelimiters(String str) {
        if (str == null) return "";
        return str.replace("|", "").replace(":", "").replace(";", "");
    }

    public static String sanitizePhoneNumber(String phone) {
        if (phone == null) return "";
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < phone.length(); i++) {
            char c = phone.charAt(i);
            if (Character.isDigit(c)) {
                clean.append(c);
            }
        }
        return clean.toString();
    }

    public static String getMaskedPassword(String prompt) {
        while (true) {
            String cleanPrompt = prompt.stripLeading();
            System.out.print(Color.LIGHT_CYAN + "  > " + Color.WHITE + cleanPrompt + Color.RESET);
            System.out.flush();

            if (!scanner.hasNextLine()) {
                throw new java.util.NoSuchElementException("End of input stream reached.");
            }
            String password = scanner.nextLine();
            if (password == null) {
                password = "";
            }
            if (password.endsWith("\r")) {
                password = password.substring(0, password.length() - 1);
            }
            password = trim(password);

            if (password.indexOf('|') != -1 || password.indexOf(':') != -1 || password.indexOf(';') != -1) {
                System.out.println(Color.RED + "  [!] Password cannot contain delimiters (|, :, ;). Please try again." + Color.RESET);
                continue;
            }
            if (!password.isEmpty()) {
                return password;
            }
            System.out.println(Color.RED + "  [!] Password cannot be empty. Please try again." + Color.RESET);
        }
    }

    // Simple and deterministic hash for passwords matching 32-bit unsigned long djb2 in C++
    public static String hashPassword(String password) {
        long hash = 5381L;
        for (int i = 0; i < password.length(); i++) {
            char c = password.charAt(i);
            hash = (((hash << 5) + hash) + (int) c) & 0xFFFFFFFFL;
        }
        return Long.toHexString(hash);
    }

    public static String getCurrentDate() {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd").format(LocalDate.now());
    }

    public static String getCurrentTimestamp() {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").format(LocalDateTime.now());
    }

    public static boolean isValidDate(String dateStr) {
        if (dateStr == null || dateStr.length() != 10 || dateStr.charAt(4) != '-' || dateStr.charAt(7) != '-') {
            return false;
        }

        try {
            int y = Integer.parseInt(dateStr.substring(0, 4));
            int m = Integer.parseInt(dateStr.substring(5, 7));
            int d = Integer.parseInt(dateStr.substring(8, 10));

            if (y < 2024 || y > 2100) return false;  // Fixed: was 2026, now 2024 for past bookings display
            if (m < 1 || m > 12) return false;

            int[] daysInMonth = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
            if ((y % 4 == 0 && y % 100 != 0) || (y % 400 == 0)) {
                daysInMonth[1] = 29;
            }
            if (d < 1 || d > daysInMonth[m - 1]) return false;

            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // Progress loader simulator - optimized for speed
    public static void showLoader(String label, int steps, int sleepMs) {
        System.out.print(Color.BOLD + Color.CYAN + "  > " + label + " " + Color.RESET);
        System.out.print(Color.BRIGHT_BLACK + "[");
        for (int i = 0; i < steps; ++i) {
            System.out.print(Color.LIGHT_CYAN + "=");
            System.out.flush();
            try {
                Thread.sleep(sleepMs);
            } catch (InterruptedException ignored) {
            }
        }
        System.out.println(Color.BRIGHT_BLACK + "]" + Color.BOLD + Color.GREEN + " Done!" + Color.RESET);
    }

    public static String getValidString(String prompt) {
        while (true) {
            String cleanPrompt = prompt.stripLeading();
            System.out.print(Color.LIGHT_CYAN + "  > " + Color.WHITE + cleanPrompt + Color.RESET);
            System.out.flush();
            if (!scanner.hasNextLine()) {
                throw new java.util.NoSuchElementException("End of input stream reached.");
            }
            String input = scanner.nextLine();
            input = trim(input);
            if (input.isEmpty()) {
                System.out.println(Color.RED + "  [!] Input cannot be empty. Please try again." + Color.RESET);
                continue;
            }
            if (input.indexOf('|') != -1 || input.indexOf(':') != -1 || input.indexOf(';') != -1) {
                System.out.println(Color.RED + "  [!] Input cannot contain delimiters (|, :, ;). Please try again." + Color.RESET);
                continue;
            }
            return input;
        }
    }

    public static int getValidInt(String prompt, int minVal, int maxVal) {
        while (true) {
            String cleanPrompt = prompt.stripLeading();
            System.out.print(Color.LIGHT_CYAN + "  > " + Color.WHITE + cleanPrompt + Color.RESET);
            System.out.flush();
            if (!scanner.hasNextLine()) {
                throw new java.util.NoSuchElementException("End of input stream reached.");
            }
            String line = scanner.nextLine();
            line = trim(line);
            try {
                int value = Integer.parseInt(line);
                if (value >= minVal && value <= maxVal) {
                    return value;
                } else {
                    System.out.println(Color.RED + "  [!] Input out of range (" + minVal + " to " + maxVal + "). Please try again." + Color.RESET);
                }
            } catch (NumberFormatException e) {
                System.out.println(Color.RED + "  [!] Invalid integer input. Please try again." + Color.RESET);
            }
        }
    }

    public static double getValidDouble(String prompt, double minVal, double maxVal) {
        while (true) {
            String cleanPrompt = prompt.stripLeading();
            System.out.print(Color.LIGHT_CYAN + "  > " + Color.WHITE + cleanPrompt + Color.RESET);
            System.out.flush();
            if (!scanner.hasNextLine()) {
                throw new java.util.NoSuchElementException("End of input stream reached.");
            }
            String line = scanner.nextLine();
            line = trim(line);
            try {
                double value = Double.parseDouble(line);
                if (value >= minVal && value <= maxVal) {
                    return value;
                } else {
                    System.out.println(Color.RED + "  [!] Input out of range (" + minVal + " to " + maxVal + "). Please try again." + Color.RESET);
                }
            } catch (NumberFormatException e) {
                System.out.println(Color.RED + "  [!] Invalid decimal input. Please try again." + Color.RESET);
            }
        }
    }

    public static char getValidGender(String prompt) {
        while (true) {
            String input = toUpper(getValidString(prompt));
            if (input.equals("M") || input.equals("F") || input.equals("O")) {
                return input.charAt(0);
            }
            System.out.println(Color.RED + "Invalid option. Please enter M, F, or O." + Color.RESET);
        }
    }

    public static String getFutureDateInput(String prompt) {
        String today = getCurrentDate();
        while (true) {
            String dateStr = getValidString(prompt);
            if (isValidDate(dateStr)) {
                if (dateStr.compareTo(today) >= 0) {
                    return dateStr;
                } else {
                    System.out.println(Color.RED + "Date of journey cannot be in the past (Today is " + today + "). Try again." + Color.RESET);
                }
            } else {
                System.out.println(Color.RED + "Invalid date format. Use YYYY-MM-DD. Try again." + Color.RESET);
            }
        }
    }

    public static void runWhatsAppAutomation() {
        Thread automationThread = new Thread(() -> {
            try {
                Thread.sleep(2500); // Wait for WhatsApp window to initialize
                Robot robot = new Robot();
                for (int attempt = 0; attempt < 4; ++attempt) {
                    // Try standard Enter
                    robot.keyPress(KeyEvent.VK_ENTER);
                    robot.keyRelease(KeyEvent.VK_ENTER);
                    Thread.sleep(200);

                    // Try Ctrl+Enter
                    robot.keyPress(KeyEvent.VK_CONTROL);
                    robot.keyPress(KeyEvent.VK_ENTER);
                    robot.keyRelease(KeyEvent.VK_ENTER);
                    robot.keyRelease(KeyEvent.VK_CONTROL);

                    Thread.sleep(1200);
                }
            } catch (Exception ignored) {
            }
        });
        automationThread.setDaemon(true);
        automationThread.start();
    }

    public static String readLineRaw() {
        if (scanner.hasNextLine()) {
            return scanner.nextLine();
        }
        return "";
    }

    // -------------------------------------------------------------------------
    // NEW METHODS BELOW
    // -------------------------------------------------------------------------

    /**
     * Returns true if dateStr (YYYY-MM-DD) is today or in the future.
     * Comparison is lexicographic, which works correctly for ISO-format dates.
     */
    public static boolean isFutureOrToday(String dateStr) {
        if (dateStr == null) return false;
        return dateStr.compareTo(getCurrentDate()) >= 0;
    }

    /**
     * Prompts for a password that meets strength requirements.
     * Loops until a valid password is entered or the user types "BACK".
     * Returns null if the user types "BACK", otherwise returns the valid password.
     */
    public static String getStrongPassword(String prompt) {
        while (true) {
            String cleanPrompt = prompt.stripLeading();
            System.out.print(Color.LIGHT_CYAN + "  > " + Color.WHITE + cleanPrompt + Color.RESET);
            System.out.flush();

            if (!scanner.hasNextLine()) {
                throw new java.util.NoSuchElementException("End of input stream reached.");
            }
            String password = scanner.nextLine();
            if (password == null) password = "";
            if (password.endsWith("\r")) {
                password = password.substring(0, password.length() - 1);
            }
            password = trim(password);

            if (password.equalsIgnoreCase("BACK")) {
                return null;
            }

            if (password.isEmpty()) {
                System.out.println(Color.RED + "  [!] Password cannot be empty. Please try again." + Color.RESET);
                continue;
            }

            if (password.indexOf('|') != -1 || password.indexOf(':') != -1 || password.indexOf(';') != -1) {
                System.out.println(Color.RED + "  [!] Password cannot contain delimiters (|, :, ;)." + Color.RESET);
                continue;
            }

            String strengthMsg = ValidationUtils.getPasswordStrengthMessage(password);
            if (!strengthMsg.isEmpty()) {
                System.out.println(Color.RED + "  [!] Weak password: " + strengthMsg + Color.RESET);
                continue;
            }

            return password;
        }
    }

    /**
     * Prompts for a valid email address.
     * Loops until a valid email is entered or the user types "BACK".
     * Returns null if the user types "BACK".
     */
    public static String getValidEmail(String prompt) {
        while (true) {
            String cleanPrompt = prompt.stripLeading();
            System.out.print(Color.LIGHT_CYAN + "  > " + Color.WHITE + cleanPrompt + Color.RESET);
            System.out.flush();

            if (!scanner.hasNextLine()) {
                throw new java.util.NoSuchElementException("End of input stream reached.");
            }
            String input = trim(scanner.nextLine());

            if (input.equalsIgnoreCase("BACK")) {
                return null;
            }

            if (input.isEmpty()) {
                System.out.println(Color.RED + "  [!] Email cannot be empty. Please try again." + Color.RESET);
                continue;
            }

            if (ValidationUtils.isValidEmail(input)) {
                return input;
            }

            System.out.println(Color.RED + "  [!] Invalid email address. Please enter a valid email (e.g. user@example.com)." + Color.RESET);
        }
    }

    /**
     * Prompts for a valid phone number.
     * Loops until a valid phone is entered or the user types "BACK".
     * Returns null if the user types "BACK".
     */
    public static String getValidPhone(String prompt) {
        while (true) {
            String cleanPrompt = prompt.stripLeading();
            System.out.print(Color.LIGHT_CYAN + "  > " + Color.WHITE + cleanPrompt + Color.RESET);
            System.out.flush();

            if (!scanner.hasNextLine()) {
                throw new java.util.NoSuchElementException("End of input stream reached.");
            }
            String input = trim(scanner.nextLine());

            if (input.equalsIgnoreCase("BACK")) {
                return null;
            }

            if (input.isEmpty()) {
                System.out.println(Color.RED + "  [!] Phone number cannot be empty. Please try again." + Color.RESET);
                continue;
            }

            if (ValidationUtils.isValidPhone(input)) {
                return input;
            }

            System.out.println(Color.RED + "  [!] Invalid phone number. Enter 10-15 digits (optional leading +)." + Color.RESET);
        }
    }

    /**
     * Prompts for a password twice, verifies they match and that the password is strong.
     * Returns the confirmed password, or null if the user types "BACK" at any prompt.
     *
     * @param createPrompt  Label shown when asking for the new password
     * @param confirmPrompt Label shown when asking for confirmation
     */
    public static String getConfirmedPassword(String createPrompt, String confirmPrompt) {
        while (true) {
            String password = getStrongPassword(createPrompt);
            if (password == null) {
                return null;  // User typed BACK
            }

            // Ask for confirmation
            String cleanConfirm = confirmPrompt.stripLeading();
            System.out.print(Color.LIGHT_CYAN + "  > " + Color.WHITE + cleanConfirm + Color.RESET);
            System.out.flush();

            if (!scanner.hasNextLine()) {
                throw new java.util.NoSuchElementException("End of input stream reached.");
            }
            String confirm = scanner.nextLine();
            if (confirm == null) confirm = "";
            if (confirm.endsWith("\r")) {
                confirm = confirm.substring(0, confirm.length() - 1);
            }
            confirm = trim(confirm);

            if (confirm.equalsIgnoreCase("BACK")) {
                return null;
            }

            if (!password.equals(confirm)) {
                System.out.println(Color.RED + "  [!] Passwords do not match. Please try again." + Color.RESET);
                continue;
            }

            return password;
        }
    }

    /**
     * Prints a separator line composed of the given character repeated 'width' times.
     *
     * @param c     The character to use (e.g. '-', '=', '*')
     * @param width The number of characters to print
     */
    public static void printSeparator(char c, int width) {
        StringBuilder sb = new StringBuilder(width);
        for (int i = 0; i < width; i++) {
            sb.append(c);
        }
        System.out.println(Color.BRIGHT_BLACK + sb.toString() + Color.RESET);
    }

    /**
     * Prints a styled section header with separators above and below.
     *
     * @param title The header text to display
     */
    public static void printSectionHeader(String title) {
        int width = 60;
        String line = "=".repeat(width);
        int padding = Math.max(0, (width - title.length() - 4) / 2);
        String padStr = " ".repeat(padding);

        System.out.println(Color.BOLD + Color.CYAN + line + Color.RESET);
        System.out.println(Color.BOLD + Color.CYAN + "  " + padStr + title + Color.RESET);
        System.out.println(Color.BOLD + Color.CYAN + line + Color.RESET);
    }
}
