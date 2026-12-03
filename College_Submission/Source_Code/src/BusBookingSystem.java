import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * BusBookingSystem — Core Controller for Aeroline Travels Reservation System.
 * Fully upgraded with RBAC (Admin, Operator, Customer), PBKDF2 authentication,
 * account lockout, transaction-safe seat booking, payment management,
 * PNR generation, HTML e-tickets, WhatsApp tracking & retry, and comprehensive analytics.
 */
public final class BusBookingSystem {

    // ── Persistent Data Stores ──────────────────────────────────────────
    private final DataStore dataStore = new DataStore();
    private List<User> users = new ArrayList<>();
    private List<Bus> buses = new ArrayList<>();
    private List<Booking> bookings = new ArrayList<>();
    private List<Payment> payments = new ArrayList<>();
    private List<CancellationRecord> cancellations = new ArrayList<>();
    private List<WhatsAppDelivery> deliveries = new ArrayList<>();
    private List<RouteRequest> routeRequests = new ArrayList<>();

    // ── Engines & Session ───────────────────────────────────────────────
    private BookingEngine bookingEngine;
    private User currentUser = new User();
    private boolean isLoggedIn = false;
    private static final Random RANDOM = new Random();

    public BusBookingSystem() {
        ConsoleUtils.enableVirtualTerminal();
        loadData();
        bookingEngine = new BookingEngine(bookings);
    }

    public synchronized void loadData() {
        users = dataStore.loadUsers();
        if (users.isEmpty()) {
            // Seed default Admin, Operator, and Customer accounts with PBKDF2
            User admin = new User("admin", SecurityManager.hashPassword("Admin@123"),
                    "System Admin", "+919876543210", "admin@aeroline.com", "ADMIN");
            User operator = new User("operator", SecurityManager.hashPassword("Operator@123"),
                    "Booking Operator 1", "+919876543211", "ops@aeroline.com", "OPERATOR");
            User cust = new User("soham", SecurityManager.hashPassword("Soham@123"),
                    "Soham Bahirat", "+919988776655", "soham@example.com", "CUSTOMER");
            users.add(admin);
            users.add(operator);
            users.add(cust);
            dataStore.saveUsers(users);
        } else {
            // Ensure default operator exists for RBAC workflow
            boolean hasOperator = false;
            for (User u : users) {
                if ("OPERATOR".equalsIgnoreCase(u.role)) { hasOperator = true; break; }
            }
            if (!hasOperator) {
                User operator = new User("operator", SecurityManager.hashPassword("Operator@123"),
                        "Booking Operator 1", "+919876543211", "ops@aeroline.com", "OPERATOR");
                users.add(operator);
                dataStore.saveUsers(users);
            }
        }

        buses = dataStore.loadBuses();
        if (buses.isEmpty()) {
            fetchOnlineBusesOrFallback();
        }

        bookings = dataStore.loadBookings();
        payments = dataStore.loadPayments();
        cancellations = dataStore.loadCancellations();
        deliveries = dataStore.loadDeliveries();
        routeRequests = dataStore.loadRouteRequests();
    }

    public synchronized void saveData() {
        dataStore.saveUsers(users);
        dataStore.saveBuses(buses);
        dataStore.saveBookings(bookings);
        dataStore.savePayments(payments);
        dataStore.saveCancellations(cancellations);
        dataStore.saveDeliveries(deliveries);
        dataStore.saveRouteRequests(routeRequests);
    }

    // ── Online Sync & Fallback ──────────────────────────────────────────
    private void fetchOnlineBusesOrFallback() {
        System.out.println(Color.CYAN + "\n  [NET] Synchronizing live bus routes from central server..." + Color.RESET);
        boolean fetched = false;
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            HttpRequest req = HttpRequest.newBuilder().uri(URI.create("https://dpaste.com/96JA75C52.txt"))
                    .timeout(Duration.ofSeconds(8)).GET().build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() == 200 && resp.body() != null && !resp.body().isBlank()) {
                List<Bus> parsed = parseBusesJson(resp.body());
                if (!parsed.isEmpty()) {
                    buses.addAll(parsed);
                    System.out.println(Color.GREEN + "  [NET] Successfully fetched " + buses.size() + " realistic routes!" + Color.RESET);
                    fetched = true;
                }
            }
        } catch (Exception ignored) {}

        if (!fetched) {
            System.out.println(Color.YELLOW + "  [NET] Central server unreachable. Loading default regional fleet..." + Color.RESET);
            buses.add(new Bus("BUS-101", "Aeroline Deccan Express", "AC Seater", "Mumbai", "Pune", "06:30 AM", "10:30 AM", 450.0, 40));
            buses.add(new Bus("BUS-102", "Aeroline Deccan Sleeper", "AC Sleeper", "Mumbai", "Pune", "11:00 PM", "05:00 AM", 800.0, 36));
            buses.add(new Bus("BUS-103", "Aeroline Konkan Special", "AC Seater", "Pune", "Goa", "07:00 AM", "05:30 PM", 1100.0, 44));
            buses.add(new Bus("BUS-104", "Aeroline Capital Cruiser", "AC Sleeper", "Mumbai", "Bengaluru", "04:00 PM", "08:00 AM", 1850.0, 36));
            buses.add(new Bus("BUS-105", "Aeroline Gujarat Express", "AC Seater", "Mumbai", "Surat", "08:00 AM", "01:30 PM", 600.0, 40));
            buses.add(new Bus("BUS-106", "Aeroline Heritage Rider", "Non-AC Seater", "Pune", "Nashik", "09:00 AM", "02:00 PM", 350.0, 48));
        }
        dataStore.saveBuses(buses);
    }

    private List<Bus> parseBusesJson(String json) {
        List<Bus> list = new ArrayList<>();
        try {
            int busesIdx = json.indexOf("\"buses\"");
            if (busesIdx == -1) return list;
            int startArr = json.indexOf('[', busesIdx);
            int endArr = json.lastIndexOf(']');
            if (startArr == -1 || endArr == -1) return list;
            String arrContent = json.substring(startArr + 1, endArr);
            Pattern objPattern = Pattern.compile("\\{([^}]+)\\}");
            Matcher m = objPattern.matcher(arrContent);
            while (m.find()) {
                String obj = m.group(1);
                Bus b = new Bus();
                b.busId = extractJsonString(obj, "busId");
                b.busName = extractJsonString(obj, "busName");
                b.busType = extractJsonString(obj, "busType");
                b.source = extractJsonString(obj, "source");
                b.destination = extractJsonString(obj, "destination");
                b.depTime = extractJsonString(obj, "depTime");
                b.arrTime = extractJsonString(obj, "arrTime");
                b.fare = extractJsonDouble(obj, "fare");
                b.totalSeats = extractJsonInt(obj, "totalSeats");
                b.status = "ACTIVE";
                if (!b.busId.isEmpty()) list.add(b);
            }
        } catch (Exception ignored) {}
        return list;
    }

    private String extractJsonString(String obj, String key) {
        Pattern p = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"");
        Matcher m = p.matcher(obj);
        return m.find() ? m.group(1) : "";
    }

    private double extractJsonDouble(String obj, String key) {
        Pattern p = Pattern.compile("\"" + key + "\"\\s*:\\s*([0-9.]+)");
        Matcher m = p.matcher(obj);
        if (m.find()) {
            try { return Double.parseDouble(m.group(1)); } catch (NumberFormatException ignored) {}
        }
        return 0.0;
    }

    private int extractJsonInt(String obj, String key) {
        Pattern p = Pattern.compile("\"" + key + "\"\\s*:\\s*([0-9]+)");
        Matcher m = p.matcher(obj);
        if (m.find()) {
            try { return Integer.parseInt(m.group(1)); } catch (NumberFormatException ignored) {}
        }
        return 0;
    }

    // ── Header & Navigation ─────────────────────────────────────────────
    public void showHeader() {
        System.out.println(Color.LIGHT_CYAN + " ╔══════════════════════════════════════════════════════════════════════════════╗");
        System.out.println(" ║" + Color.CYAN + "   ___  _____  ___   ___  _     ___ _   _ _____   _______  _____ ___  ___   " + Color.LIGHT_CYAN + "║");
        System.out.println(" ║" + Color.CYAN + "  / _ \\|  ___|/ _ \\ / _ \\| |   |_ _| \\ | |  ___|  \\ \\ / //  ___/  _ \\/  _ \\  " + Color.LIGHT_CYAN + "║");
        System.out.println(" ║" + Color.CYAN + " / /_\\ \\ |__ |   / | / \\ | |    | ||  \\| | |__     \\ V / \\ `--.| / \\ | / \\ | " + Color.LIGHT_CYAN + "║");
        System.out.println(" ║" + Color.CYAN + " |  _  |  __||  _ \\| \\_/ | |___ | || |\\  |  __|     | |   `--. \\ \\_/ | \\_/ | " + Color.LIGHT_CYAN + "║");
        System.out.println(" ║" + Color.CYAN + " |_| |_|____||_| \\_\\\\___/|_____|___|_| \\_|____|     |_|  \\____/ \\___/ \\___/  " + Color.LIGHT_CYAN + "║");
        System.out.println(" ║                                                                             ║");
        System.out.println(" ║                  " + Color.BOLD + Color.YELLOW + "* * *  A E R O L I N E   T R A V E L S  * * *" + Color.RESET + Color.LIGHT_CYAN + "                 ║");
        String timeStr = "Live: " + TemporalAuthorizationService.getLiveFormattedTimestamp();
        System.out.println(" ║  " + Color.YELLOW + String.format("%-74s", timeStr) + Color.LIGHT_CYAN + " ║");
        System.out.println(" ╚══════════════════════════════════════════════════════════════════════════════╝" + Color.RESET);
    }

    public void handleStartMenu() {
        while (!isLoggedIn) {
            ConsoleUtils.clearScreen();
            showHeader();
            System.out.println(Color.BRIGHT_BLACK + "  ┌────────────────────────────────────────────────────────┐" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│" + Color.BOLD + Color.WHITE + "                   [ MAIN PORTAL MENU ]                  " + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println(Color.BRIGHT_BLACK + "  ├────────────────────────────────────────────────────────┤" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_BLUE + "1. " + Color.RESET + String.format("%-51s", "Customer Login") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_BLUE + "2. " + Color.RESET + String.format("%-51s", "Register Passenger Account") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_BLUE + "3. " + Color.RESET + String.format("%-51s", "Booking Operator Portal") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_BLUE + "4. " + Color.RESET + String.format("%-51s", "Administrator Console") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "5. " + Color.RESET + String.format("%-51s", "Quick Ticket Verification (by PNR)") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.RED + "6. " + Color.RESET + String.format("%-51s", "Exit Application") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println(Color.BRIGHT_BLACK + "  └────────────────────────────────────────────────────────┘" + Color.RESET);
            System.out.println();

            int choice = ConsoleUtils.getValidInt("  Select Option (1-6): ", 1, 6);
            switch (choice) {
                case 1: handleLogin("CUSTOMER"); break;
                case 2: handleRegister("CUSTOMER"); break;
                case 3: handleLogin("OPERATOR"); break;
                case 4: handleLogin("ADMIN"); break;
                case 5: quickVerifyTicketFlow(); break;
                case 6:
                    ConsoleUtils.clearScreen();
                    System.out.println(Color.BOLD + Color.GREEN + "\n  Thank you for choosing Aeroline Travels! Happy journey ahead!\n" + Color.RESET);
                    saveData();
                    return;
            }
        }

        if ("ADMIN".equals(currentUser.role)) {
            handleAdminMenu();
        } else if ("OPERATOR".equals(currentUser.role)) {
            handleOperatorMenu();
        } else {
            handleCustomerMenu();
        }
    }

    // ── Authentication & Security ───────────────────────────────────────
    public void handleLogin(String expectedRole) {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ " + expectedRole + " SECURE LOGIN ]" + Color.RESET);
        System.out.println("  ====================================");
        String username = ConsoleUtils.toLower(ConsoleUtils.getValidString("  Enter Username: "));

        User matchedUser = null;
        for (User u : users) {
            if (u.username.equals(username)) {
                matchedUser = u;
                break;
            }
        }

        if (matchedUser == null) {
            System.out.println(Color.RED + "\n  Error: Invalid username or password." + Color.RESET);
            System.out.println("  Press Enter to return...");
            ConsoleUtils.readLineRaw();
            return;
        }

        // Account Lockout Verification
        if (SecurityManager.checkAccountLocked(matchedUser.lockoutUntil)) {
            long remaining = SecurityManager.getLockoutRemainingSeconds(matchedUser.lockoutUntil);
            System.out.println(Color.RED + "\n  [SECURITY ALERT] Account is locked due to repeated failed attempts." + Color.RESET);
            System.out.println("  Please wait " + (remaining / 60 + 1) + " minutes before attempting to log in again.");
            System.out.println("  Press Enter to return...");
            ConsoleUtils.readLineRaw();
            return;
        }

        String password = ConsoleUtils.getMaskedPassword("  Enter Password: ");

        if (SecurityManager.verifyPassword(password, matchedUser.passwordHash)) {
            // Verify Role
            if (!expectedRole.equals(matchedUser.role)) {
                System.out.println(Color.RED + "\n  [ACCESS DENIED] User '" + username + "' is not authorized as " + expectedRole + "." + Color.RESET);
                System.out.println("  Press Enter to return...");
                ConsoleUtils.readLineRaw();
                return;
            }

            // Verify Temporal Authorization (Day, Date & Time TRBAC)
            TemporalAuthorizationService.AuthResult temporalAuth = TemporalAuthorizationService.isRoleAuthorizedNow(expectedRole);
            if (!temporalAuth.isAuthorized) {
                System.out.println(Color.RED + "\n  [TEMPORAL ACCESS RESTRICTED] " + temporalAuth.reason + Color.RESET);
                System.out.println("  Audit details: " + temporalAuth.auditDetails);
                System.out.println("  Press Enter to return...");
                ConsoleUtils.readLineRaw();
                return;
            }

            // Successful authentication: Reset failed attempts & upgrade legacy hash
            matchedUser.failedAttempts = 0;
            matchedUser.lockoutUntil = 0L;
            matchedUser.lastLogin = ConsoleUtils.getCurrentTimestamp();

            if (SecurityManager.isLegacyHash(matchedUser.passwordHash)) {
                matchedUser.passwordHash = SecurityManager.hashPassword(password);
            }
            dataStore.saveUsers(users);

            currentUser = matchedUser;
            isLoggedIn = true;
            ConsoleUtils.showLoader("\n  Authenticating PBKDF2 credentials...", 8, 12);
            System.out.println(Color.GREEN + "  Access Granted! Welcome back, " + currentUser.fullName + " [" + currentUser.role + "]." + Color.RESET);
            System.out.println("\n  Press Enter to continue...");
            ConsoleUtils.readLineRaw();
        } else {
            // Failed attempt: increment & check lockout
            matchedUser.failedAttempts++;
            if (matchedUser.failedAttempts >= SecurityManager.MAX_FAILED_ATTEMPTS) {
                matchedUser.lockoutUntil = SecurityManager.computeLockoutUntil();
                System.out.println(Color.RED + "\n  [LOCKOUT] 5 failed attempts reached! Account locked for 15 minutes." + Color.RESET);
            } else {
                int attemptsLeft = SecurityManager.MAX_FAILED_ATTEMPTS - matchedUser.failedAttempts;
                System.out.println(Color.RED + "\n  Error: Invalid username or password. (" + attemptsLeft + " attempts remaining)" + Color.RESET);
            }
            dataStore.saveUsers(users);
            System.out.println("  Press Enter to return...");
            ConsoleUtils.readLineRaw();
        }
    }

    public void handleRegister(String role) {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ REGISTER NEW " + role + " ACCOUNT ]" + Color.RESET);
        System.out.println("  ===========================================");

        String username;
        while (true) {
            username = ConsoleUtils.toLower(ConsoleUtils.getValidString("  Choose Username: "));
            if (username.length() < 3 || username.length() > 20) {
                System.out.println(Color.RED + "  Username must be between 3 and 20 characters." + Color.RESET);
                continue;
            }
            boolean exists = false;
            for (User u : users) {
                if (u.username.equals(username)) { exists = true; break; }
            }
            if (!exists) break;
            System.out.println(Color.RED + "  Username '" + username + "' is already taken. Please choose another." + Color.RESET);
        }

        String fullName;
        while (true) {
            fullName = ConsoleUtils.getValidString("  Full Name: ");
            if (ValidationUtils.isValidName(fullName)) break;
            System.out.println(Color.RED + "  Invalid name. Please enter a valid name (letters and spaces only)." + Color.RESET);
        }

        String email = ConsoleUtils.getValidEmail("  Email Address: ");
        if ("BACK".equalsIgnoreCase(email)) return;
        for (User u : users) {
            if (u.email != null && u.email.equalsIgnoreCase(email)) {
                System.out.println(Color.YELLOW + "  [!] Notice: An account with this email already exists." + Color.RESET);
            }
        }

        String phone = ConsoleUtils.getValidPhone("  WhatsApp / Mobile Phone (with country code e.g. +919876543210): ");
        if ("BACK".equalsIgnoreCase(phone)) return;

        System.out.println(Color.CYAN + "\n  [Password Requirements: min 8 chars, 1 uppercase, 1 lowercase, 1 digit, 1 special char]" + Color.RESET);
        String password = ConsoleUtils.getConfirmedPassword("  Create Strong Password: ", "  Confirm Password       : ");
        if (password == null) {
            System.out.println(Color.YELLOW + "  Registration cancelled." + Color.RESET);
            return;
        }

        String hash = SecurityManager.hashPassword(password);
        User newUser = new User(username, hash, fullName, phone, email, role);
        users.add(newUser);
        dataStore.saveUsers(users);

        ConsoleUtils.showLoader("\n  Creating encrypted profile and database entry...", 8, 15);
        System.out.println(Color.GREEN + "  Account registered successfully! You can now log in." + Color.RESET);
        System.out.println("\n  Press Enter to continue...");
        ConsoleUtils.readLineRaw();
    }

    public void handleLogout() {
        ConsoleUtils.showLoader("\n  Saving transactions and securely signing out...", 8, 12);
        isLoggedIn = false;
        currentUser = new User();
        System.out.println(Color.GREEN + "  Successfully logged out!" + Color.RESET);
        System.out.println("\n  Press Enter to return to main portal...");
        ConsoleUtils.readLineRaw();
        handleStartMenu();
    }

    // ── Customer Dashboard ──────────────────────────────────────────────
    public void handleCustomerMenu() {
        while (isLoggedIn && "CUSTOMER".equals(currentUser.role)) {
            ConsoleUtils.clearScreen();
            showHeader();
            System.out.println(Color.BRIGHT_BLACK + "  ┌────────────────────────────────────────────────────────┐" + Color.RESET);
            String title = "Welcome, " + currentUser.fullName + " (Passenger)";
            System.out.println("  " + Color.BRIGHT_BLACK + "│ " + Color.BOLD + Color.YELLOW + String.format("%-55s", title) + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println(Color.BRIGHT_BLACK + "  ├────────────────────────────────────────────────────────┤" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "1. " + Color.RESET + String.format("%-51s", "Search Buses & Book Tickets") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "2. " + Color.RESET + String.format("%-51s", "View My Tickets & Print E-Ticket") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "3. " + Color.RESET + String.format("%-51s", "Cancel a Booking (with Refund)") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "4. " + Color.RESET + String.format("%-51s", "View Profile / Edit Contact Info") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "5. " + Color.RESET + String.format("%-51s", "Reschedule a Booking") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "6. " + Color.RESET + String.format("%-51s", "My Travel Stats & Loyalty Points") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "7. " + Color.RESET + String.format("%-51s", "Verify Ticket Status by PNR") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "8. " + Color.RESET + String.format("%-51s", "Request a New Bus Route") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.RED + "9. " + Color.RESET + String.format("%-51s", "Logout") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println(Color.BRIGHT_BLACK + "  └────────────────────────────────────────────────────────┘" + Color.RESET);
            System.out.println();

            int choice = ConsoleUtils.getValidInt("  Choose Option (1-9): ", 1, 9);
            switch (choice) {
                case 1: bookTicketsFlow(currentUser.username); break;
                case 2: viewCustomerTickets(); break;
                case 3: cancelBookingFlow(currentUser.username); break;
                case 4: viewCustomerProfile(); break;
                case 5: rescheduleBookingFlow(currentUser.username); break;
                case 6: ReportService.printPassengerDashboard(currentUser.username, bookings, buses, cancellations);
                        System.out.println("\n  Press Enter to continue..."); ConsoleUtils.readLineRaw(); break;
                case 7: quickVerifyTicketFlow(); break;
                case 8: requestRouteFlow(); break;
                case 9: handleLogout(); break;
            }
        }
    }

    // ── Operator Dashboard ──────────────────────────────────────────────
    public void handleOperatorMenu() {
        while (isLoggedIn && "OPERATOR".equals(currentUser.role)) {
            ConsoleUtils.clearScreen();
            showHeader();
            System.out.println(Color.BRIGHT_BLACK + "  ┌────────────────────────────────────────────────────────┐" + Color.RESET);
            String title = "Operator: " + currentUser.fullName;
            System.out.println("  " + Color.BRIGHT_BLACK + "│ " + Color.BOLD + Color.YELLOW + String.format("%-55s", title) + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println(Color.BRIGHT_BLACK + "  ├────────────────────────────────────────────────────────┤" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "1. " + Color.RESET + String.format("%-51s", "Register Passenger Account") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "2. " + Color.RESET + String.format("%-51s", "Book Ticket (for Walk-in / Passenger)") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "3. " + Color.RESET + String.format("%-51s", "Today's & Upcoming Bookings (Ops Dashboard)") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "4. " + Color.RESET + String.format("%-51s", "Verify Ticket by PNR") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "5. " + Color.RESET + String.format("%-51s", "Cancel Passenger Ticket") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "6. " + Color.RESET + String.format("%-51s", "WhatsApp Delivery Audit & Manual Retry") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "7. " + Color.RESET + String.format("%-51s", "Reschedule a Booking") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "8. " + Color.RESET + String.format("%-51s", "View Bus Fleet Schedules") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.RED + "9. " + Color.RESET + String.format("%-51s", "Logout") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println(Color.BRIGHT_BLACK + "  └────────────────────────────────────────────────────────┘" + Color.RESET);
            System.out.println();

            int choice = ConsoleUtils.getValidInt("  Choose Option (1-9): ", 1, 9);
            switch (choice) {
                case 1: handleRegister("CUSTOMER"); break;
                case 2:
                    String targetUser = ConsoleUtils.getValidString("  Enter Passenger Username (or 'walkin'): ");
                    bookTicketsFlow(targetUser);
                    break;
                case 3:
                    ReportService.printOperatorDashboard(bookings, buses);
                    System.out.println("\n  Press Enter to continue..."); ConsoleUtils.readLineRaw();
                    break;
                case 4: quickVerifyTicketFlow(); break;
                case 5:
                    String cancelUser = ConsoleUtils.getValidString("  Enter Passenger Username to Cancel: ");
                    cancelBookingFlow(cancelUser);
                    break;
                case 6: waDeliveryAuditFlow(); break;
                case 7:
                    String reschedUser = ConsoleUtils.getValidString("  Enter Passenger Username to Reschedule: ");
                    rescheduleBookingFlow(reschedUser);
                    break;
                case 8: viewBusesAdmin(); break;
                case 9: handleLogout(); break;
            }
        }
    }

    // ── Administrator Dashboard ─────────────────────────────────────────
    public void handleAdminMenu() {
        while (isLoggedIn && "ADMIN".equals(currentUser.role)) {
            ConsoleUtils.clearScreen();
            showHeader();
            System.out.println(Color.BRIGHT_BLACK + "  ┌────────────────────────────────────────────────────────┐" + Color.RESET);
            String title = "Administrator: " + currentUser.fullName;
            System.out.println("  " + Color.BRIGHT_BLACK + "│ " + Color.BOLD + Color.YELLOW + String.format("%-55s", title) + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println(Color.BRIGHT_BLACK + "  ├────────────────────────────────────────────────────────┤" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "1.  " + Color.RESET + String.format("%-50s", "Add New Bus Schedule") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "2.  " + Color.RESET + String.format("%-50s", "View All Fleet Buses") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "3.  " + Color.RESET + String.format("%-50s", "Edit Bus Schedule / Status") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "4.  " + Color.RESET + String.format("%-50s", "Delete / Deactivate Bus Schedule") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "5.  " + Color.RESET + String.format("%-50s", "System-Wide Bookings & Sales Report") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "6.  " + Color.RESET + String.format("%-50s", "Platform Analytics & Revenue Dashboard") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "7.  " + Color.RESET + String.format("%-50s", "Bus-Wise Booking & Utility Report") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "8.  " + Color.RESET + String.format("%-50s", "Monthly Revenue Breakdown") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "9.  " + Color.RESET + String.format("%-50s", "Manage Registered Users & Operators") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "10. " + Color.RESET + String.format("%-50s", "Force Cancel Booking (Admin Override)") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "11. " + Color.RESET + String.format("%-50s", "Process Pending Cancellation Refunds") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "12. " + Color.RESET + String.format("%-50s", "WhatsApp Delivery Audit & Manual Retry") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "13. " + Color.RESET + String.format("%-50s", "Export All Bookings to CSV (with PNR)") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "14. " + Color.RESET + String.format("%-50s", "Review & Approve Route Requests") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "15. " + Color.RESET + String.format("%-50s", "Verify Ticket by PNR") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.LIGHT_CYAN + "16. " + Color.RESET + String.format("%-50s", "Manage Temporal Access & Shift Policy (TRBAC)") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.RED + "17. " + Color.RESET + String.format("%-50s", "Purge All Booking History") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println("  " + Color.BRIGHT_BLACK + "│  " + Color.RED + "18. " + Color.RESET + String.format("%-50s", "Logout") + Color.BRIGHT_BLACK + "│" + Color.RESET);
            System.out.println(Color.BRIGHT_BLACK + "  └────────────────────────────────────────────────────────┘" + Color.RESET);
            System.out.println();

            int choice = ConsoleUtils.getValidInt("  Choose Option (1-18): ", 1, 18);
            switch (choice) {
                case 1: addBusSchedule(); break;
                case 2: viewBusesAdmin(); break;
                case 3: editBusSchedule(); break;
                case 4: deleteBusSchedule(); break;
                case 5: viewAllBookingsAdmin(); break;
                case 6:
                    ReportService.printAdminDashboard(users, buses, bookings, payments, cancellations, deliveries);
                    System.out.println("\n  Press Enter to continue..."); ConsoleUtils.readLineRaw();
                    break;
                case 7:
                    ReportService.printBusWiseReport(buses, bookings);
                    System.out.println("\n  Press Enter to continue..."); ConsoleUtils.readLineRaw();
                    break;
                case 8:
                    ReportService.printMonthlyRevenue(bookings);
                    System.out.println("\n  Press Enter to continue..."); ConsoleUtils.readLineRaw();
                    break;
                case 9: manageUsersAdmin(); break;
                case 10: forceCancelBookingAdmin(); break;
                case 11: processRefundsAdminFlow(); break;
                case 12: waDeliveryAuditFlow(); break;
                case 13: exportBookingsCSV(); break;
                case 14: viewAndApproveRouteRequests(); break;
                case 15: quickVerifyTicketFlow(); break;
                case 16: manageTemporalAccessAdminFlow(); break;
                case 17: clearAllBookingsFlow(); break;
                case 18: handleLogout(); break;
            }
        }
    }

    // ── Booking Flow ────────────────────────────────────────────────────
    public void bookTicketsFlow(String bookingUsername) {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ SEARCH FOR BUS DEPARTURES ]" + Color.RESET);
        System.out.println("  =============================");

        String source = ConsoleUtils.getValidString("  Origin City      : ");
        String destination = ConsoleUtils.getValidString("  Destination City : ");
        String dateOfJourney = ConsoleUtils.getFutureDateInput("  Journey Date (YYYY-MM-DD): ");

        // Temporal Authorization: Validate Advance Booking Window (Today to Max Days)
        TemporalAuthorizationService.AuthResult dateAuth = TemporalAuthorizationService.isDateAuthorizedForBooking(dateOfJourney);
        if (!dateAuth.isAuthorized) {
            System.out.println(Color.RED + "\n  [TEMPORAL AUTHORIZATION DENIED] " + dateAuth.reason + Color.RESET);
            System.out.println("  " + dateAuth.auditDetails);
            System.out.println("\n  Press Enter to continue...");
            ConsoleUtils.readLineRaw();
            return;
        }

        List<Bus> matchingBuses = new ArrayList<>();
        String resolvedSource = "";
        String resolvedDest = "";

        // Tier 1: Exact active bus match
        for (Bus b : buses) {
            if (b.isActive() && ConsoleUtils.toLower(b.source).equals(ConsoleUtils.toLower(source)) &&
                    ConsoleUtils.toLower(b.destination).equals(ConsoleUtils.toLower(destination))) {
                matchingBuses.add(b);
                resolvedSource = b.source;
                resolvedDest = b.destination;
            }
        }

        // Tier 2: Fuzzy match
        if (matchingBuses.isEmpty()) {
            for (Bus b : buses) {
                if (b.isActive() && ConsoleUtils.cityMatches(b.source, source) &&
                        ConsoleUtils.cityMatches(b.destination, destination)) {
                    matchingBuses.add(b);
                    resolvedSource = b.source;
                    resolvedDest = b.destination;
                }
            }
            if (!matchingBuses.isEmpty()) {
                System.out.println(Color.YELLOW + "\n  [*] Auto-corrected: '" + source + "' → '" + resolvedSource
                        + "', '" + destination + "' → '" + resolvedDest + "'" + Color.RESET);
                try { Thread.sleep(1000); } catch (InterruptedException ignored) {}
            }
        }

        if (matchingBuses.isEmpty()) {
            Set<String> allSources = new HashSet<>();
            Set<String> allDests = new HashSet<>();
            for (Bus b : buses) {
                if (b.isActive()) { allSources.add(b.source); allDests.add(b.destination); }
            }
            System.out.println(Color.RED + "\n  No operational buses found for route '" + source + " to " + destination + "'." + Color.RESET);
            System.out.print(Color.YELLOW + "  Available Origin Cities : " + String.join(", ", allSources) + "\n");
            System.out.print("  Available Destinations  : " + String.join(", ", allDests) + "\n" + Color.RESET);
            System.out.println("\n  Press Enter to continue...");
            ConsoleUtils.readLineRaw();
            return;
        }

        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.GREEN + "\n  Buses Running From " + ConsoleUtils.toUpper(resolvedSource)
                + " to " + ConsoleUtils.toUpper(resolvedDest) + " on " + dateOfJourney + ":" + Color.RESET);
        System.out.println("  " + Color.BRIGHT_BLACK + "┌──────────┬──────────────────────┬───────────────┬──────────┬──────────┬──────────────┐" + Color.RESET);
        System.out.println("  " + Color.BRIGHT_BLACK + "│ " + Color.BOLD + Color.CYAN + String.format("%-9s", "Bus ID")
                + Color.BRIGHT_BLACK + "│ " + Color.BOLD + Color.CYAN + String.format("%-21s", "Bus Name")
                + Color.BRIGHT_BLACK + "│ " + Color.BOLD + Color.CYAN + String.format("%-14s", "Type")
                + Color.BRIGHT_BLACK + "│ " + Color.BOLD + Color.CYAN + String.format("%-9s", "Dept")
                + Color.BRIGHT_BLACK + "│ " + Color.BOLD + Color.CYAN + String.format("%-9s", "Arrv")
                + Color.BRIGHT_BLACK + "│ " + Color.BOLD + Color.CYAN + String.format("%-13s", "Fare (INR)")
                + Color.BRIGHT_BLACK + "│" + Color.RESET);
        System.out.println("  " + Color.BRIGHT_BLACK + "├──────────┼──────────────────────┼───────────────┼──────────┼──────────┼──────────────┤" + Color.RESET);

        for (Bus b : matchingBuses) {
            System.out.println("  " + Color.BRIGHT_BLACK + "│ " + Color.RESET + String.format("%-9s", b.busId)
                    + Color.BRIGHT_BLACK + "│ " + Color.RESET + String.format("%-21s", b.busName)
                    + Color.BRIGHT_BLACK + "│ " + Color.RESET + String.format("%-14s", b.busType)
                    + Color.BRIGHT_BLACK + "│ " + Color.RESET + String.format("%-9s", b.depTime)
                    + Color.BRIGHT_BLACK + "│ " + Color.RESET + String.format("%-9s", b.arrTime)
                    + Color.BRIGHT_BLACK + "│ " + Color.GREEN + "Rs. " + String.format(Locale.US, "%-8.2f", b.fare)
                    + Color.RESET + Color.BRIGHT_BLACK + "│" + Color.RESET);
        }
        System.out.println("  " + Color.BRIGHT_BLACK + "└──────────┴──────────────────────┴───────────────┴──────────┴──────────┴──────────────┘" + Color.RESET);

        Bus selectedBus = null;
        while (selectedBus == null) {
            String selectedId = ConsoleUtils.toUpper(ConsoleUtils.getValidString("\n  Enter Bus ID to Book (or 'BACK' to cancel): "));
            if ("BACK".equals(selectedId)) return;
            for (Bus b : matchingBuses) {
                if (b.busId.equals(selectedId)) { selectedBus = b; break; }
            }
            if (selectedBus == null) {
                System.out.println(Color.RED + "  Invalid Bus ID. Please select from the list above." + Color.RESET);
            }
        }

        // Temporal Authorization: Verify bus departure is not in the past or within cutoff window
        TemporalAuthorizationService.AuthResult depAuth = TemporalAuthorizationService.isBookingAuthorizedForBus(dateOfJourney, selectedBus.depTime);
        if (!depAuth.isAuthorized) {
            System.out.println(Color.RED + "\n  [TEMPORAL CUTOFF RESTRICTION] " + depAuth.reason + Color.RESET);
            System.out.println("  Audit details: " + depAuth.auditDetails);
            System.out.println("\n  Press Enter to return...");
            ConsoleUtils.readLineRaw();
            return;
        }

        // Occupied seats via BookingEngine
        Set<Integer> occupiedSeats = bookingEngine.getOccupiedSeats(selectedBus.busId, dateOfJourney);
        int totalSeats = selectedBus.totalSeats;
        int availableSeatsCount = totalSeats - occupiedSeats.size();

        if (availableSeatsCount <= 0) {
            System.out.println(Color.RED + "\n  Sorry! This bus is fully booked for the selected date." + Color.RESET);
            System.out.println("  Press Enter to return...");
            ConsoleUtils.readLineRaw();
            return;
        }

        // Render Seat Map
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ SEAT MAP: " + selectedBus.busName + " (" + selectedBus.busId + ") ]" + Color.RESET);
        System.out.println("  Date: " + dateOfJourney + " | Route: " + selectedBus.source + " -> " + selectedBus.destination);
        System.out.println("  ========================================================");

        int rows = totalSeats / 4;
        System.out.println("\n           [ FRONT / DRIVER ]");
        System.out.println("     ┌────────────────────────────┐");
        for (int r = 0; r < rows; ++r) {
            System.out.print("      ");
            for (int col = 0; col < 4; ++col) {
                int seatNum = (r * 4) + col + 1;
                boolean isOccupied = occupiedSeats.contains(seatNum);
                String seatStr = (seatNum < 10) ? ("0" + seatNum) : String.valueOf(seatNum);
                if (isOccupied) {
                    System.out.print(Color.RED + "[" + Color.BOLD + "XX" + Color.RESET + Color.RED + "]" + Color.RESET);
                } else {
                    System.out.print(Color.GREEN + "[" + Color.BOLD + seatStr + Color.RESET + Color.GREEN + "]" + Color.RESET);
                }
                if (col == 1) System.out.print("   |   ");
                else if (col != 3) System.out.print(" ");
            }
            System.out.println();
        }
        System.out.println("     └────────────────────────────┘");
        System.out.println("  Legend: " + Color.GREEN + "[##] Available" + Color.RESET + "   " + Color.RED + "[XX] Occupied / Booked" + Color.RESET);
        System.out.println("  Available seats: " + availableSeatsCount + " / " + totalSeats);
        System.out.println("  ========================================================");

        int ticketsToBook = ConsoleUtils.getValidInt("\n  Enter number of tickets to book (1-6): ", 1, Math.min(6, availableSeatsCount));
        List<Integer> selectedSeats = new ArrayList<>();
        for (int i = 0; i < ticketsToBook; ++i) {
            while (true) {
                int seat = ConsoleUtils.getValidInt("  Select Seat Number for passenger " + (i + 1) + " (1-" + totalSeats + "): ", 1, totalSeats);
                if (occupiedSeats.contains(seat)) {
                    System.out.println(Color.RED + "  Seat " + seat + " is already occupied. Choose another." + Color.RESET);
                } else if (selectedSeats.contains(seat)) {
                    System.out.println(Color.RED + "  You have already selected Seat " + seat + "." + Color.RESET);
                } else {
                    selectedSeats.add(seat);
                    break;
                }
            }
        }

        // Passenger Details
        List<Passenger> passengers = new ArrayList<>();
        System.out.println(Color.BOLD + Color.CYAN + "\n  [ PASSENGER DETAILS ]" + Color.RESET);
        for (int i = 0; i < ticketsToBook; ++i) {
            System.out.println(Color.BOLD + "\n  Passenger #" + (i + 1) + " (Seat " + selectedSeats.get(i) + "):" + Color.RESET);
            Passenger p = new Passenger();
            while (true) {
                p.name = ConsoleUtils.getValidString("    Full Name : ");
                if (ValidationUtils.isValidName(p.name)) break;
                System.out.println(Color.RED + "    Invalid name format. Please enter letters and spaces only." + Color.RESET);
            }
            p.age = ConsoleUtils.getValidInt("    Age (1-120): ", 1, 120);
            p.gender = ConsoleUtils.getValidGender("    Gender (M/F/O): ");
            passengers.add(p);
        }

        // Fare Calculation
        double totalFare = bookingEngine.calculateFare(selectedBus.fare, ticketsToBook);
        double baseFare = selectedBus.fare * ticketsToBook;
        double tax = totalFare - baseFare;

        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.YELLOW + "\n  [ TRANSACTION & FARE SUMMARY ]" + Color.RESET);
        System.out.println("  --------------------------------------------------------");
        System.out.println("  Bus Service : " + selectedBus.busName + " (" + selectedBus.busId + ")");
        System.out.println("  Route       : " + selectedBus.source + " -> " + selectedBus.destination);
        System.out.println("  Travel Date : " + dateOfJourney + " | Dept: " + selectedBus.depTime);
        System.out.println("  Seats Booked: " + selectedSeats);
        System.out.println("  Passengers  : " + ticketsToBook);
        System.out.println("  --------------------------------------------------------");
        System.out.printf("  Base Fare   : Rs. %.2f%n", baseFare);
        System.out.printf("  GST (5%%)    : Rs. %.2f%n", tax);
        System.out.printf(Color.GREEN + "  Total Fare  : Rs. %.2f%n" + Color.RESET, totalFare);
        System.out.println("  --------------------------------------------------------");

        String confirm = ConsoleUtils.toUpper(ConsoleUtils.getValidString("  Proceed to secure payment? (Y/N): "));
        if (!"Y".equals(confirm)) {
            System.out.println(Color.RED + "\n  Booking cancelled." + Color.RESET);
            System.out.println("  Press Enter to return...");
            ConsoleUtils.readLineRaw();
            return;
        }

        // Payment Gateway Workflow
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.CYAN + "\n  [ SECURE PAYMENT GATEWAY ]" + Color.RESET);
        System.out.printf("  Payable Amount: " + Color.GREEN + "Rs. %.2f%n" + Color.RESET, totalFare);
        System.out.println("\n  Select Payment Method:");
        System.out.println("  1. UPI Instant (GPay / PhonePe / Paytm)");
        System.out.println("  2. Credit / Debit Card");
        System.out.println("  3. Internet Banking");
        System.out.println("  4. Cash Payment (Operator Counter)");

        int payMethod = ConsoleUtils.getValidInt("  Choose Payment Method (1-4): ", 1, 4);
        String methodStr = (payMethod == 1) ? "UPI" : (payMethod == 2) ? "CARD" : (payMethod == 3) ? "NETBANKING" : "CASH";

        if (payMethod == 1) {
            System.out.println("  UPI Request sent to: " + bookingUsername + "@aeroline");
            ConsoleUtils.getValidString("  Press Enter once UPI payment is authorized on your mobile...");
        } else if (payMethod == 2) {
            ConsoleUtils.getValidString("  Card Number (16 Digits): ");
            ConsoleUtils.getValidString("  Expiry (MM/YY): ");
            ConsoleUtils.getMaskedPassword("  CVV (3 Digits): ");
            int mockOtp = 100000 + RANDOM.nextInt(900000);
            System.out.println(Color.YELLOW + "\n  [SMS OTP Gateway] Security verification code: " + mockOtp + Color.RESET);
            int otp = ConsoleUtils.getValidInt("  Enter OTP: ", 100000, 999999);
            while (otp != mockOtp) {
                System.out.print(Color.RED + "  Incorrect OTP. Try again (Hint: " + mockOtp + "): " + Color.RESET);
                otp = ConsoleUtils.getValidInt("", 100000, 999999);
            }
        } else if (payMethod == 3) {
            ConsoleUtils.getValidInt("  Choose Bank (1. SBI  2. HDFC  3. ICICI): ", 1, 3);
            ConsoleUtils.getValidString("  NetBanking ID: ");
            ConsoleUtils.getMaskedPassword("  Password: ");
        } else {
            System.out.println("  [Counter Cash] Cash received by operator " + currentUser.fullName);
        }

        ConsoleUtils.showLoader("  Authorizing payment transaction with banking gateway...", 10, 15);

        // Transaction-Safe Atomic Seat Reservation
        String pnr = TicketService.generatePNR(dateOfJourney);
        String bkId = bookingEngine.generateBookingId();
        String payRef = "PAY-" + (10000 + RANDOM.nextInt(90000));
        String now = ConsoleUtils.getCurrentTimestamp();

        Booking newBk = new Booking(bkId, pnr, bookingUsername, selectedBus.busId, dateOfJourney,
                selectedSeats, passengers, totalFare, "SUCCESSFUL", payRef, "BOOKED", now);

        boolean reserved = bookingEngine.reserveSeats(newBk);
        if (!reserved) {
            System.out.println(Color.RED + "\n  [CONCURRENCY CONFLICT] Seat conflict detected! One of the seats was just reserved by another passenger." + Color.RESET);
            System.out.println("  Payment has been voided. Please choose different seats.");
            System.out.println("  Press Enter to return...");
            ConsoleUtils.readLineRaw();
            return;
        }

        // Record Payment & Save
        Payment pmt = new Payment(payRef, bkId, bookingUsername, totalFare, methodStr, "SUCCESSFUL", now, "Confirmed ticket purchase");
        payments.add(pmt);
        saveData();

        System.out.println(Color.GREEN + "\n  [SUCCESS] Payment verified & seats confirmed!" + Color.RESET);
        System.out.println("  PNR Number : " + Color.BOLD + Color.YELLOW + pnr + Color.RESET);
        System.out.println("  Booking ID : " + Color.BOLD + bkId + Color.RESET);

        // HTML Ticket Generation
        TicketService.generateHtmlTicket(newBk, selectedBus);
        String ticketPath = "tickets/ticket_" + newBk.bookingId + ".html";
        ConsoleUtils.openBrowser(ticketPath);
        System.out.println(Color.CYAN + "  [✓] E-Ticket (with Boarding QR) opened in browser: " + ticketPath + Color.RESET);

        // WhatsApp Automatic Dispatch
        String userPhone = currentUser.phone;
        for (User u : users) {
            if (u.username.equals(bookingUsername)) { userPhone = u.phone; break; }
        }

        if (ValidationUtils.isValidPhone(userPhone)) {
            System.out.println(Color.YELLOW + "\n  [WhatsApp] Dispatching confirmed e-ticket to registered number (" + userPhone + ")..." + Color.RESET);
            String waMsg = WhatsAppService.buildConfirmationMessage(currentUser, newBk, selectedBus);
            WhatsAppService.sendTicketWithTracking(dataStore, deliveries, newBk.bookingId, userPhone, waMsg, ticketPath, false);
        } else {
            System.out.println(Color.RED + "\n  [WhatsApp] Passenger has no valid registered WhatsApp phone number on file." + Color.RESET);
        }

        System.out.println("\n  Press Enter to view printed e-ticket receipt...");
        ConsoleUtils.readLineRaw();

        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println();
        TicketService.printTicketToConsole(newBk, selectedBus, userPhone);

        System.out.println("\n  Press Enter to return to dashboard...");
        ConsoleUtils.readLineRaw();
    }

    // ── Ticket View & Print ─────────────────────────────────────────────
    public void viewCustomerTickets() {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ MY BOOKING HISTORY & TICKETS ]" + Color.RESET);
        System.out.println("  ================================");

        List<Booking> myBookings = new ArrayList<>();
        for (Booking bk : bookings) {
            if (bk.username.equals(currentUser.username)) myBookings.add(bk);
        }

        if (myBookings.isEmpty()) {
            System.out.println(Color.RED + "  No bookings found for your account." + Color.RESET);
            System.out.println("\n  Press Enter to return...");
            ConsoleUtils.readLineRaw();
            return;
        }

        System.out.println("  " + "─".repeat(90));
        System.out.printf("  %-18s %-12s %-10s %-12s %-12s %-12s %s%n",
                "PNR", "Booking ID", "Bus ID", "Travel Date", "Fare Paid", "Status", "Booked On");
        System.out.println("  " + "─".repeat(90));

        for (Booking bk : myBookings) {
            String statusStr = "BOOKED".equals(bk.status) ? Color.GREEN + "CONFIRMED" + Color.RESET
                    : Color.RED + "CANCELLED" + Color.RESET;
            String ts = bk.timestamp.length() >= 10 ? bk.timestamp.substring(0, 10) : bk.timestamp;
            System.out.printf("  %-18s %-12s %-10s %-12s Rs. %-8.2f %-21s %s%n",
                    bk.pnr, bk.bookingId, bk.busId, bk.date, bk.farePaid, statusStr, ts);
        }
        System.out.println("  " + "─".repeat(90));

        String query = ConsoleUtils.toUpper(ConsoleUtils.getValidString("\n  Enter PNR or Booking ID to view details (or 'BACK'): "));
        if ("BACK".equals(query)) return;

        Booking matched = null;
        for (Booking bk : myBookings) {
            if (query.equals(bk.pnr) || query.equals(bk.bookingId)) { matched = bk; break; }
        }

        if (matched != null) {
            Bus busObj = findBus(matched.busId);
            ConsoleUtils.clearScreen();
            showHeader();
            System.out.println();
            TicketService.printTicketToConsole(matched, busObj, currentUser.phone);

            System.out.println("\n  Options: 1. Open HTML E-Ticket in Browser  2. Send Copy to WhatsApp  3. Back");
            int opt = ConsoleUtils.getValidInt("  Choose Option (1-3): ", 1, 3);
            if (opt == 1) {
                TicketService.generateHtmlTicket(matched, busObj);
                ConsoleUtils.openBrowser("tickets/ticket_" + matched.bookingId + ".html");
            } else if (opt == 2) {
                String targetPhone = currentUser.phone;
                System.out.println("  Send to: 1. Registered Number (" + targetPhone + ")  2. Other Number");
                if (ConsoleUtils.getValidInt("  Select: ", 1, 2) == 2) {
                    targetPhone = ConsoleUtils.getValidPhone("  Enter WhatsApp Number: ");
                }
                String waMsg = WhatsAppService.buildTicketCopyMessage(currentUser, matched, busObj);
                WhatsAppService.sendTicketWithTracking(dataStore, deliveries, matched.bookingId, targetPhone, waMsg, "tickets/ticket_" + matched.bookingId + ".html", true);
            }
        } else {
            System.out.println(Color.RED + "  Ticket not found." + Color.RESET);
        }
        System.out.println("\n  Press Enter to continue...");
        ConsoleUtils.readLineRaw();
    }

    // ── Cancellation & Refund Workflow ──────────────────────────────────
    public void cancelBookingFlow(String username) {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ CANCEL TICKET BOOKING & INITIATE REFUND ]" + Color.RESET);
        System.out.println("  ===========================================");

        List<Booking> active = new ArrayList<>();
        for (Booking bk : bookings) {
            if (bk.username.equals(username) && "BOOKED".equals(bk.status)) active.add(bk);
        }

        if (active.isEmpty()) {
            System.out.println(Color.RED + "  No active confirmed bookings found." + Color.RESET);
            System.out.println("\n  Press Enter to return...");
            ConsoleUtils.readLineRaw();
            return;
        }

        System.out.println("  " + "─".repeat(75));
        System.out.printf("  %-18s %-12s %-10s %-12s %s%n", "PNR", "Booking ID", "Bus ID", "Date", "Fare Paid");
        System.out.println("  " + "─".repeat(75));
        for (Booking bk : active) {
            System.out.printf("  %-18s %-12s %-10s %-12s Rs. %.2f%n", bk.pnr, bk.bookingId, bk.busId, bk.date, bk.farePaid);
        }
        System.out.println("  " + "─".repeat(75));

        String query = ConsoleUtils.toUpper(ConsoleUtils.getValidString("\n  Enter PNR or Booking ID to Cancel (or 'BACK'): "));
        if ("BACK".equals(query)) return;

        Booking target = null;
        for (Booking bk : active) {
            if (query.equals(bk.pnr) || query.equals(bk.bookingId)) { target = bk; break; }
        }

        if (target != null && TicketService.canCancelBooking(target)) {
            Bus busObj = findBus(target.busId);
            TemporalAuthorizationService.AuthResult cancelAuth = TemporalAuthorizationService.isCancellationAuthorized(target.date, busObj.depTime);
            if (!cancelAuth.isAuthorized) {
                System.out.println(Color.RED + "\n  [TEMPORAL CANCELLATION RESTRICTED] " + cancelAuth.reason + Color.RESET);
                System.out.println("  Audit details: " + cancelAuth.auditDetails);
                System.out.println("\n  Press Enter to return...");
                ConsoleUtils.readLineRaw();
                return;
            }

            double refund = bookingEngine.calculateRefund(target.farePaid, "STANDARD");
            double penalty = target.farePaid - refund;

            System.out.printf("\n  Original Fare Paid   : Rs. %.2f%n", target.farePaid);
            System.out.printf("  Cancellation Fee (10%%): Rs. %.2f%n", penalty);
            System.out.printf(Color.GREEN + "  Refund Payable (90%%)  : Rs. %.2f%n" + Color.RESET, refund);

            String confirm = ConsoleUtils.toUpper(ConsoleUtils.getValidString("  Confirm ticket cancellation? Seats will be immediately released. (Y/N): "));
            if ("Y".equals(confirm)) {
                target.status = "CANCELLED";
                target.paymentStatus = "REFUNDED";

                String cxlRef = TicketService.generateCancellationRef();
                String reason = ConsoleUtils.getValidString("  Reason for cancellation (optional): ");
                CancellationRecord cr = new CancellationRecord(cxlRef, target.bookingId, target.username,
                        target.farePaid, refund, "PENDING", ConsoleUtils.getCurrentTimestamp(), reason);
                cancellations.add(cr);
                saveData();

                ConsoleUtils.showLoader("\n  Cancelling reservation & restoring seat availability...", 8, 15);
                System.out.println(Color.GREEN + "  [✓] Ticket successfully cancelled! Reference: " + Color.BOLD + cxlRef + Color.RESET);
                System.out.printf("  Refund of Rs. %.2f has been marked as PENDING and scheduled for credit.%n", refund);
            } else {
                System.out.println(Color.YELLOW + "  Cancellation aborted." + Color.RESET);
            }
        } else {
            System.out.println(Color.RED + "  Invalid or ineligible booking record." + Color.RESET);
        }
        System.out.println("\n  Press Enter to continue...");
        ConsoleUtils.readLineRaw();
    }

    // ── Reschedule Workflow ─────────────────────────────────────────────
    public void rescheduleBookingFlow(String username) {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ RESCHEDULE A JOURNEY ]" + Color.RESET);
        System.out.println("  ========================");

        List<Booking> active = new ArrayList<>();
        for (Booking bk : bookings) {
            if (bk.username.equals(username) && "BOOKED".equals(bk.status)) active.add(bk);
        }
        if (active.isEmpty()) {
            System.out.println(Color.RED + "  No active bookings available to reschedule." + Color.RESET);
            System.out.println("\n  Press Enter to return...");
            ConsoleUtils.readLineRaw();
            return;
        }

        System.out.println("  Active Bookings:");
        for (Booking bk : active) {
            System.out.printf("  PNR: %-18s | ID: %-10s | Bus: %-8s | Current Date: %s%n",
                    bk.pnr, bk.bookingId, bk.busId, bk.date);
        }

        String query = ConsoleUtils.toUpper(ConsoleUtils.getValidString("\n  Enter PNR or Booking ID to Reschedule (or BACK): "));
        if ("BACK".equals(query)) return;

        Booking target = null;
        for (Booking bk : active) {
            if (query.equals(bk.pnr) || query.equals(bk.bookingId)) { target = bk; break; }
        }

        if (target == null) {
            System.out.println(Color.RED + "  Booking not found." + Color.RESET);
            System.out.println("\n  Press Enter to continue..."); ConsoleUtils.readLineRaw();
            return;
        }

        System.out.println(Color.CYAN + "  Rescheduling fee is Rs. 50 per seat." + Color.RESET);
        String newDate = ConsoleUtils.getFutureDateInput("  Enter New Journey Date (YYYY-MM-DD): ");

        if (newDate.equals(target.date)) {
            System.out.println(Color.YELLOW + "  New date is identical to current date. No changes made." + Color.RESET);
            System.out.println("\n  Press Enter to continue..."); ConsoleUtils.readLineRaw();
            return;
        }

        // Temporal Authorization: Verify rescheduling cutoff deadline
        Bus busObj = findBus(target.busId);
        TemporalAuthorizationService.AuthResult reschedAuth = TemporalAuthorizationService.isReschedulingAuthorized(target.date, busObj.depTime, newDate);
        if (!reschedAuth.isAuthorized) {
            System.out.println(Color.RED + "\n  [TEMPORAL RESCHEDULING RESTRICTED] " + reschedAuth.reason + Color.RESET);
            System.out.println("  Audit details: " + reschedAuth.auditDetails);
            System.out.println("\n  Press Enter to continue...");
            ConsoleUtils.readLineRaw();
            return;
        }

        // Check if same seats are free on the new date
        Set<Integer> occOnNewDate = bookingEngine.getOccupiedSeats(target.busId, newDate);
        for (int s : target.seatNumbers) {
            if (occOnNewDate.contains(s)) {
                System.out.println(Color.RED + "  Seat " + s + " is already occupied on " + newDate + ". Please choose another date or cancel and rebook." + Color.RESET);
                System.out.println("\n  Press Enter to continue..."); ConsoleUtils.readLineRaw();
                return;
            }
        }

        double fee = 50.0 * target.seatNumbers.size();
        System.out.printf("  Reschedule Fee: Rs. %.2f%n", fee);
        String confirm = ConsoleUtils.toUpper(ConsoleUtils.getValidString("  Confirm reschedule from " + target.date + " to " + newDate + "? (Y/N): "));
        if ("Y".equals(confirm)) {
            target.date = newDate;
            target.farePaid += fee;
            target.pnr = TicketService.generatePNR(newDate); // Update PNR for new date
            target.timestamp = ConsoleUtils.getCurrentTimestamp();
            saveData();
            ConsoleUtils.showLoader("  Updating reservation records...", 8, 15);
            System.out.println(Color.GREEN + "  [✓] Booking successfully rescheduled to " + newDate + "!" + Color.RESET);
            System.out.println("  New PNR: " + Color.BOLD + target.pnr + Color.RESET);
        }
        System.out.println("\n  Press Enter to continue...");
        ConsoleUtils.readLineRaw();
    }

    // ── Quick Ticket Verification (PNR) ─────────────────────────────────
    public void quickVerifyTicketFlow() {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ QUICK TICKET VERIFICATION (BY PNR) ]" + Color.RESET);
        System.out.println("  =======================================");

        String pnr = ConsoleUtils.toUpper(ConsoleUtils.getValidString("  Enter PNR (e.g. PNR-20261124-12345): "));
        Booking bk = TicketService.findBookingByPNR(pnr, bookings);

        if (bk != null) {
            Bus busObj = findBus(bk.busId);
            ConsoleUtils.clearScreen();
            showHeader();
            System.out.println();
            TicketService.printTicketToConsole(bk, busObj, "Verified Contact");
            System.out.println("\n  Options: 1. Open HTML Boarding Pass  2. Back");
            if (ConsoleUtils.getValidInt("  Choose: ", 1, 2) == 1) {
                TicketService.generateHtmlTicket(bk, busObj);
                ConsoleUtils.openBrowser("tickets/ticket_" + bk.bookingId + ".html");
            }
        } else {
            System.out.println(Color.RED + "\n  [INVALID PNR] No confirmed booking found matching '" + pnr + "'." + Color.RESET);
        }
        System.out.println("\n  Press Enter to continue...");
        ConsoleUtils.readLineRaw();
    }

    // ── Profile Management ──────────────────────────────────────────────
    public void viewCustomerProfile() {
        while (true) {
            ConsoleUtils.clearScreen();
            showHeader();
            System.out.println(Color.BOLD + Color.WHITE + "\n  [ USER PROFILE ]" + Color.RESET);
            System.out.println("  =================");
            System.out.println("  Username   : " + currentUser.username);
            System.out.println("  Full Name  : " + currentUser.fullName);
            System.out.println("  Phone No.  : " + currentUser.phone);
            System.out.println("  Email      : " + currentUser.email);
            System.out.println("  Role       : " + currentUser.role);
            System.out.println("  Registered : " + currentUser.createdAt);
            System.out.println("  Last Login : " + currentUser.lastLogin);
            System.out.println("  --------------------------------------------------------");
            System.out.println("  1. Update Registered Mobile / WhatsApp Number");
            System.out.println("  2. Update Email Address");
            System.out.println("  3. Change Account Password");
            System.out.println("  4. Return to Dashboard");
            System.out.println("  --------------------------------------------------------");

            int choice = ConsoleUtils.getValidInt("  Choose Option (1-4): ", 1, 4);
            if (choice == 1) {
                String newPhone = ConsoleUtils.getValidPhone("  Enter New Mobile Number: ");
                if (!"BACK".equalsIgnoreCase(newPhone)) {
                    currentUser.phone = newPhone;
                    saveData();
                    System.out.println(Color.GREEN + "  Mobile number updated successfully!" + Color.RESET);
                    ConsoleUtils.readLineRaw();
                }
            } else if (choice == 2) {
                String newEmail = ConsoleUtils.getValidEmail("  Enter New Email: ");
                if (!"BACK".equalsIgnoreCase(newEmail)) {
                    currentUser.email = newEmail;
                    saveData();
                    System.out.println(Color.GREEN + "  Email updated successfully!" + Color.RESET);
                    ConsoleUtils.readLineRaw();
                }
            } else if (choice == 3) {
                String oldPass = ConsoleUtils.getMaskedPassword("  Enter Current Password: ");
                if (SecurityManager.verifyPassword(oldPass, currentUser.passwordHash)) {
                    String newPass = ConsoleUtils.getConfirmedPassword("  Enter New Password    : ", "  Confirm New Password  : ");
                    if (newPass != null) {
                        currentUser.passwordHash = SecurityManager.hashPassword(newPass);
                        saveData();
                        System.out.println(Color.GREEN + "  Password changed successfully with PBKDF2 encryption!" + Color.RESET);
                    }
                } else {
                    System.out.println(Color.RED + "  Incorrect current password." + Color.RESET);
                }
                ConsoleUtils.readLineRaw();
            } else {
                break;
            }
        }
    }

    // ── Admin Fleet Management ──────────────────────────────────────────
    public void addBusSchedule() {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ ADD NEW BUS SCHEDULE ]" + Color.RESET);
        System.out.println("  ========================");

        String id;
        while (true) {
            id = ConsoleUtils.toUpper(ConsoleUtils.getValidString("  Enter Unique Bus ID (e.g. BUS-201): "));
            if (!ValidationUtils.isValidBusId(id)) {
                System.out.println(Color.RED + "  Invalid Bus ID format. Use alphanumeric characters (e.g. BUS-201)." + Color.RESET);
                continue;
            }
            boolean exists = false;
            for (Bus b : buses) {
                if (b.busId.equals(id)) { exists = true; break; }
            }
            if (!exists) break;
            System.out.println(Color.RED + "  Bus ID already exists. Enter a unique ID." + Color.RESET);
        }

        String name = ConsoleUtils.getValidString("  Enter Bus Name: ");
        System.out.println("  Select Bus Type: 1. AC Seater  2. Non-AC Seater  3. AC Sleeper  4. Non-AC Sleeper");
        int t = ConsoleUtils.getValidInt("  Selection (1-4): ", 1, 4);
        String type = (t == 1) ? "AC Seater" : (t == 2) ? "Non-AC Seater" : (t == 3) ? "AC Sleeper" : "Non-AC Sleeper";

        String source = ConsoleUtils.getValidString("  Origin City      : ");
        String destination = ConsoleUtils.getValidString("  Destination City : ");
        String dep = ConsoleUtils.getValidString("  Departure Time (e.g. 09:30 AM): ");
        String arr = ConsoleUtils.getValidString("  Arrival Time (e.g. 05:00 PM): ");
        double fare = ConsoleUtils.getValidDouble("  Fare (INR): ", 10.0, 50000.0);

        int seats;
        while (true) {
            seats = ConsoleUtils.getValidInt("  Total Seats (multiple of 4, 8 to 60): ", 8, 60);
            if (ValidationUtils.isValidSeatCount(seats)) break;
            System.out.println(Color.RED + "  Total seats must be a multiple of 4." + Color.RESET);
        }

        Bus b = new Bus(id, name, type, source, destination, dep, arr, fare, seats, "ACTIVE", "");
        buses.add(b);
        dataStore.saveBuses(buses);
        ConsoleUtils.showLoader("  Registering bus routing schema...", 8, 15);
        System.out.println(Color.GREEN + "  Bus " + id + " registered successfully!" + Color.RESET);
        System.out.println("\n  Press Enter to continue...");
        ConsoleUtils.readLineRaw();
    }

    public void viewBusesAdmin() {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ ALL FLEET BUSES ]" + Color.RESET);
        System.out.println("  ===================");
        System.out.println("  " + "─".repeat(95));
        System.out.printf("  %-10s %-20s %-15s %-12s %-12s %-10s %-8s %s%n",
                "Bus ID", "Bus Name", "Type", "From", "To", "Fare", "Seats", "Status");
        System.out.println("  " + "─".repeat(95));
        for (Bus b : buses) {
            String stat = "ACTIVE".equalsIgnoreCase(b.status) ? Color.GREEN + "ACTIVE" + Color.RESET : Color.RED + "INACTIVE" + Color.RESET;
            System.out.printf("  %-10s %-20s %-15s %-12s %-12s Rs.%-6.2f %-8d %s%n",
                    b.busId, b.busName, b.busType, b.source, b.destination, b.fare, b.totalSeats, stat);
        }
        System.out.println("  " + "─".repeat(95));
        System.out.println("\n  Press Enter to return...");
        ConsoleUtils.readLineRaw();
    }

    public void editBusSchedule() {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ EDIT BUS SCHEDULE / STATUS ]" + Color.RESET);
        System.out.println("  ==============================");
        String id = ConsoleUtils.toUpper(ConsoleUtils.getValidString("  Enter Bus ID to Edit: "));
        Bus b = findBus(id);
        if (b == null) {
            System.out.println(Color.RED + "  Bus ID not found." + Color.RESET);
            ConsoleUtils.readLineRaw();
            return;
        }

        System.out.println("  (Press Enter to leave field unchanged)");
        System.out.print("  Name [" + b.busName + "]: ");
        String name = ConsoleUtils.trim(ConsoleUtils.readLineRaw());
        if (!name.isEmpty()) b.busName = name;

        System.out.print("  Dept Time [" + b.depTime + "]: ");
        String dep = ConsoleUtils.trim(ConsoleUtils.readLineRaw());
        if (!dep.isEmpty()) b.depTime = dep;

        System.out.print("  Arrv Time [" + b.arrTime + "]: ");
        String arr = ConsoleUtils.trim(ConsoleUtils.readLineRaw());
        if (!arr.isEmpty()) b.arrTime = arr;

        System.out.print("  Fare [" + b.fare + "]: ");
        String f = ConsoleUtils.trim(ConsoleUtils.readLineRaw());
        if (!f.isEmpty()) {
            try { b.fare = Double.parseDouble(f); } catch (NumberFormatException ignored) {}
        }

        System.out.print("  Status (ACTIVE / INACTIVE) [" + b.status + "]: ");
        String st = ConsoleUtils.trim(ConsoleUtils.readLineRaw()).toUpperCase();
        if ("ACTIVE".equals(st) || "INACTIVE".equals(st)) b.status = st;

        dataStore.saveBuses(buses);
        System.out.println(Color.GREEN + "  Bus details updated successfully!" + Color.RESET);
        ConsoleUtils.readLineRaw();
    }

    public void deleteBusSchedule() {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ DEACTIVATE / DELETE BUS ]" + Color.RESET);
        System.out.println("  ===========================");
        String id = ConsoleUtils.toUpper(ConsoleUtils.getValidString("  Enter Bus ID: "));
        Bus b = findBus(id);
        if (b == null) {
            System.out.println(Color.RED + "  Bus not found." + Color.RESET);
            ConsoleUtils.readLineRaw();
            return;
        }
        System.out.println("  1. Deactivate (Mark INACTIVE, keep bookings safe)");
        System.out.println("  2. Permanently Delete from Database");
        int ch = ConsoleUtils.getValidInt("  Choose: ", 1, 2);
        if (ch == 1) {
            b.status = "INACTIVE";
            dataStore.saveBuses(buses);
            System.out.println(Color.GREEN + "  Bus " + id + " marked as INACTIVE." + Color.RESET);
        } else {
            String cf = ConsoleUtils.toUpper(ConsoleUtils.getValidString("  Confirm permanent deletion? (YES/NO): "));
            if ("YES".equals(cf)) {
                buses.remove(b);
                dataStore.saveBuses(buses);
                System.out.println(Color.GREEN + "  Bus deleted permanently." + Color.RESET);
            }
        }
        ConsoleUtils.readLineRaw();
    }

    public void viewAllBookingsAdmin() {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ ALL SYSTEM BOOKINGS ]" + Color.RESET);
        System.out.println("  =======================");
        if (bookings.isEmpty()) {
            System.out.println(Color.RED + "  No bookings recorded." + Color.RESET);
        } else {
            System.out.println("  " + "─".repeat(100));
            System.out.printf("  %-18s %-12s %-12s %-10s %-12s %-10s %-12s %s%n",
                    "PNR", "Booking ID", "User", "Bus ID", "Date", "Fare", "Status", "Timestamp");
            System.out.println("  " + "─".repeat(100));
            for (Booking bk : bookings) {
                String stat = "BOOKED".equals(bk.status) ? Color.GREEN + "CONFIRMED" + Color.RESET : Color.RED + "CANCELLED" + Color.RESET;
                System.out.printf("  %-18s %-12s %-12s %-10s %-12s Rs.%-7.2f %-21s %s%n",
                        bk.pnr, bk.bookingId, bk.username, bk.busId, bk.date, bk.farePaid, stat, bk.timestamp);
            }
            System.out.println("  " + "─".repeat(100));
        }
        System.out.println("\n  Press Enter to continue...");
        ConsoleUtils.readLineRaw();
    }

    public void manageUsersAdmin() {
        while (true) {
            ConsoleUtils.clearScreen();
            showHeader();
            System.out.println(Color.BOLD + Color.WHITE + "\n  [ USER & OPERATOR MANAGEMENT ]" + Color.RESET);
            System.out.println("  ==============================");
            System.out.println("  " + "─".repeat(80));
            System.out.printf("  %-15s %-22s %-18s %-10s %s%n", "Username", "Full Name", "Phone", "Role", "Lockout");
            System.out.println("  " + "─".repeat(80));
            for (User u : users) {
                String lock = SecurityManager.checkAccountLocked(u.lockoutUntil) ? Color.RED + "LOCKED" + Color.RESET : Color.GREEN + "OK" + Color.RESET;
                System.out.printf("  %-15s %-22s %-18s %-10s %s%n", u.username, u.fullName, u.phone, u.role, lock);
            }
            System.out.println("  " + "─".repeat(80));
            System.out.println("  1. Add New Booking Operator");
            System.out.println("  2. Reset User Password");
            System.out.println("  3. Unlock a Locked Account");
            System.out.println("  4. Delete User Account");
            System.out.println("  5. Back");

            int ch = ConsoleUtils.getValidInt("  Choose: ", 1, 5);
            if (ch == 1) {
                handleRegister("OPERATOR");
            } else if (ch == 2) {
                String un = ConsoleUtils.toLower(ConsoleUtils.getValidString("  Username: "));
                User target = findUser(un);
                if (target != null) {
                    String p = ConsoleUtils.getConfirmedPassword("  New Password: ", "  Confirm: ");
                    if (p != null) {
                        target.passwordHash = SecurityManager.hashPassword(p);
                        dataStore.saveUsers(users);
                        System.out.println(Color.GREEN + "  Password reset with PBKDF2!" + Color.RESET);
                    }
                } else System.out.println(Color.RED + "  User not found." + Color.RESET);
                ConsoleUtils.readLineRaw();
            } else if (ch == 3) {
                String un = ConsoleUtils.toLower(ConsoleUtils.getValidString("  Username: "));
                User target = findUser(un);
                if (target != null) {
                    target.failedAttempts = 0;
                    target.lockoutUntil = 0L;
                    dataStore.saveUsers(users);
                    System.out.println(Color.GREEN + "  Account unlocked!" + Color.RESET);
                }
                ConsoleUtils.readLineRaw();
            } else if (ch == 4) {
                String un = ConsoleUtils.toLower(ConsoleUtils.getValidString("  Username to delete: "));
                if (un.equals(currentUser.username)) {
                    System.out.println(Color.RED + "  Cannot delete your own account." + Color.RESET);
                } else {
                    User target = findUser(un);
                    if (target != null) {
                        users.remove(target);
                        dataStore.saveUsers(users);
                        System.out.println(Color.GREEN + "  User deleted." + Color.RESET);
                    }
                }
                ConsoleUtils.readLineRaw();
            } else break;
        }
    }

    public void forceCancelBookingAdmin() {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ ADMIN FORCE CANCEL BOOKING ]" + Color.RESET);
        String pnr = ConsoleUtils.toUpper(ConsoleUtils.getValidString("  Enter PNR to Force Cancel: "));
        Booking bk = TicketService.findBookingByPNR(pnr, bookings);
        if (bk != null && "BOOKED".equals(bk.status)) {
            bk.status = "CANCELLED";
            bk.paymentStatus = "REFUNDED";
            CancellationRecord cr = new CancellationRecord(TicketService.generateCancellationRef(),
                    bk.bookingId, bk.username, bk.farePaid, bk.farePaid, "PENDING",
                    ConsoleUtils.getCurrentTimestamp(), "Admin Force Cancellation");
            cancellations.add(cr);
            saveData();
            System.out.println(Color.GREEN + "  [✓] Booking " + pnr + " has been force-cancelled by administrator." + Color.RESET);
        } else {
            System.out.println(Color.RED + "  Booking not found or already cancelled." + Color.RESET);
        }
        ConsoleUtils.readLineRaw();
    }

    public void processRefundsAdminFlow() {
        ConsoleUtils.clearScreen();
        showHeader();
        ReportService.printCancellationReport(cancellations);
        System.out.println("\n  Options: 1. Process / Approve All Pending Refunds  2. Back");
        if (ConsoleUtils.getValidInt("  Choose: ", 1, 2) == 1) {
            int count = 0;
            for (CancellationRecord cr : cancellations) {
                if ("PENDING".equals(cr.refundStatus)) {
                    cr.refundStatus = "PROCESSED";
                    count++;
                }
            }
            saveData();
            System.out.println(Color.GREEN + "  [✓] " + count + " pending refunds marked as PROCESSED." + Color.RESET);
        }
        ConsoleUtils.readLineRaw();
    }

    public void waDeliveryAuditFlow() {
        ConsoleUtils.clearScreen();
        showHeader();
        ReportService.printWhatsAppDeliveryReport(deliveries);
        System.out.println("\n  Options: 1. Retry Failed Deliveries  2. Manual Send to PNR  3. Back");
        int ch = ConsoleUtils.getValidInt("  Choose: ", 1, 3);
        if (ch == 1) {
            for (WhatsAppDelivery d : deliveries) {
                if ("FAILED".equals(d.status) || "UNKNOWN".equals(d.status)) {
                    Booking bk = findBookingById(d.bookingId);
                    if (bk != null) {
                        Bus b = findBus(bk.busId);
                        User u = findUser(bk.username);
                        String msg = WhatsAppService.buildConfirmationMessage(u != null ? u : currentUser, bk, b);
                        WhatsAppService.sendTicketWithTracking(dataStore, deliveries, bk.bookingId, d.phone, msg, "tickets/ticket_" + bk.bookingId + ".html", true);
                    }
                }
            }
        } else if (ch == 2) {
            String pnr = ConsoleUtils.toUpper(ConsoleUtils.getValidString("  Enter PNR: "));
            Booking bk = TicketService.findBookingByPNR(pnr, bookings);
            if (bk != null) {
                Bus b = findBus(bk.busId);
                String ph = ConsoleUtils.getValidPhone("  Enter Recipient Phone: ");
                String msg = WhatsAppService.buildConfirmationMessage(currentUser, bk, b);
                WhatsAppService.sendTicketWithTracking(dataStore, deliveries, bk.bookingId, ph, msg, "tickets/ticket_" + bk.bookingId + ".html", true);
            } else System.out.println(Color.RED + "  PNR not found." + Color.RESET);
        }
        ConsoleUtils.readLineRaw();
    }

    public void exportBookingsCSV() {
        ConsoleUtils.clearScreen();
        showHeader();
        String filename = "bookings_export_" + ConsoleUtils.getCurrentDate() + ".csv";
        try (FileWriter csv = new FileWriter(filename, StandardCharsets.UTF_8)) {
            csv.write("PNR,Booking ID,Username,Bus ID,Travel Date,Seats,Passengers,Fare Paid,Payment Status,Status,Timestamp\n");
            for (Booking bk : bookings) {
                StringBuilder seatList = new StringBuilder();
                for (int s : bk.seatNumbers) seatList.append(s).append(";");
                StringBuilder passList = new StringBuilder();
                for (Passenger p : bk.passengers) passList.append(p.name).append("(").append(p.age).append("/").append(p.gender).append(");");
                csv.write(String.format("%s,%s,%s,%s,%s,\"%s\",\"%s\",%.2f,%s,%s,%s\n",
                        bk.pnr, bk.bookingId, bk.username, bk.busId, bk.date, seatList, passList,
                        bk.farePaid, bk.paymentStatus, bk.status, bk.timestamp));
            }
            System.out.println(Color.GREEN + "  [✓] Exported " + bookings.size() + " bookings to " + filename + Color.RESET);
        } catch (IOException e) {
            System.out.println(Color.RED + "  Failed to write CSV file." + Color.RESET);
        }
        ConsoleUtils.readLineRaw();
    }

    public void viewAndApproveRouteRequests() {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ ROUTE REQUESTS ]" + Color.RESET);
        if (routeRequests.isEmpty()) {
            System.out.println(Color.BRIGHT_BLACK + "  No route requests on file." + Color.RESET);
            ConsoleUtils.readLineRaw();
            return;
        }
        for (RouteRequest rr : routeRequests) {
            String stat = "APPROVED".equals(rr.status) ? Color.GREEN + rr.status + Color.RESET
                    : "REJECTED".equals(rr.status) ? Color.RED + rr.status + Color.RESET : Color.YELLOW + rr.status + Color.RESET;
            System.out.printf("  ID: %-10s | User: %-12s | %s → %s | Pref: %s [%s]%n",
                    rr.requestId, rr.username, rr.source, rr.destination, rr.preferredTime, stat);
        }
        String reqId = ConsoleUtils.toUpper(ConsoleUtils.getValidString("\n  Enter Request ID to Review (or BACK): "));
        if ("BACK".equals(reqId)) return;
        RouteRequest target = null;
        for (RouteRequest rr : routeRequests) {
            if (rr.requestId.equals(reqId)) { target = rr; break; }
        }
        if (target != null && "PENDING".equals(target.status)) {
            System.out.println("  1. Approve & Add Bus Route  2. Reject Request  3. Cancel");
            int act = ConsoleUtils.getValidInt("  Choose: ", 1, 3);
            if (act == 1) {
                String bid = "BUS-" + (200 + RANDOM.nextInt(800));
                Bus b = new Bus(bid, "Aeroline " + target.source + " Express", "AC Seater",
                        target.source, target.destination, target.preferredTime, "08:00 PM", 650.0, 40, "ACTIVE", "");
                buses.add(b);
                dataStore.saveBuses(buses);
                target.status = "APPROVED";
                target.adminReply = "Approved by admin. Added as bus " + bid;
                dataStore.saveRouteRequests(routeRequests);
                System.out.println(Color.GREEN + "  [✓] Route approved and Bus " + bid + " created!" + Color.RESET);
            } else if (act == 2) {
                target.status = "REJECTED";
                target.adminReply = ConsoleUtils.getValidString("  Reason for rejection: ");
                dataStore.saveRouteRequests(routeRequests);
                System.out.println(Color.RED + "  Request rejected." + Color.RESET);
            }
        }
        ConsoleUtils.readLineRaw();
    }

    public void clearAllBookingsFlow() {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.RED + "\n  [!] WARNING: Purging all bookings, payments, and cancellations." + Color.RESET);
        if ("YES".equalsIgnoreCase(ConsoleUtils.getValidString("  Type 'YES' to confirm: "))) {
            bookings.clear();
            payments.clear();
            cancellations.clear();
            deliveries.clear();
            saveData();
            System.out.println(Color.GREEN + "  All booking transaction logs purged." + Color.RESET);
        }
        ConsoleUtils.readLineRaw();
    }

    public void requestRouteFlow() {
        ConsoleUtils.clearScreen();
        showHeader();
        System.out.println(Color.BOLD + Color.WHITE + "\n  [ REQUEST A NEW BUS ROUTE ]" + Color.RESET);
        String src = ConsoleUtils.getValidString("  Origin City      : ");
        String dst = ConsoleUtils.getValidString("  Destination City : ");
        String pt = ConsoleUtils.getValidString("  Preferred Time   : ");
        String notes = ConsoleUtils.getValidString("  Notes / Reason   : ");
        String reqId = "RRQ-" + (10000 + RANDOM.nextInt(90000));
        RouteRequest rr = new RouteRequest(reqId, currentUser.username, src, dst, pt, notes, "PENDING", ConsoleUtils.getCurrentTimestamp(), "");
        routeRequests.add(rr);
        dataStore.saveRouteRequests(routeRequests);
        System.out.println(Color.GREEN + "  [✓] Route request submitted! ID: " + reqId + Color.RESET);
        ConsoleUtils.readLineRaw();
    }

    // ── Temporal Authorization Management Flow ──────────────────────────
    public void manageTemporalAccessAdminFlow() {
        while (true) {
            ConsoleUtils.clearScreen();
            showHeader();
            TemporalAuthorizationService.printPolicySummary();
            System.out.println("\n  Temporal Configuration Actions:");
            System.out.println("  1. Update Booking Operator Shift Hours");
            System.out.println("  2. Update Advance Booking Horizon (Days)");
            System.out.println("  3. Update Departure & Cancellation Cutoff Windows");
            System.out.println("  4. Toggle 24/7 Emergency Policy Override");
            System.out.println("  5. Return to Administrator Console");

            int ch = ConsoleUtils.getValidInt("  Choose Option (1-5): ", 1, 5);
            if (ch == 1) {
                int sH = ConsoleUtils.getValidInt("  Shift Start Hour (0-23): ", 0, 23);
                int sM = ConsoleUtils.getValidInt("  Shift Start Minute (0-59): ", 0, 59);
                int eH = ConsoleUtils.getValidInt("  Shift End Hour (0-23): ", 0, 23);
                int eM = ConsoleUtils.getValidInt("  Shift End Minute (0-59): ", 0, 59);
                TemporalAuthorizationService.updateOperatorShift(sH, sM, eH, eM);
                System.out.println(Color.GREEN + "  [✓] Operator counter shift updated successfully!" + Color.RESET);
                ConsoleUtils.readLineRaw();
            } else if (ch == 2) {
                int days = ConsoleUtils.getValidInt("  Max Advance Booking Days (1-365): ", 1, 365);
                TemporalAuthorizationService.updateAdvanceBookingDays(days);
                System.out.println(Color.GREEN + "  [✓] Advance booking horizon set to " + days + " days!" + Color.RESET);
                ConsoleUtils.readLineRaw();
            } else if (ch == 3) {
                int bMins = ConsoleUtils.getValidInt("  Booking Cutoff (Minutes before departure, 0-180): ", 0, 180);
                int cHours = ConsoleUtils.getValidInt("  Cancellation Cutoff (Hours before departure, 0-48): ", 0, 48);
                int rHours = ConsoleUtils.getValidInt("  Reschedule Cutoff (Hours before departure, 0-48): ", 0, 48);
                TemporalAuthorizationService.updateCutoffs(bMins, cHours, rHours);
                System.out.println(Color.GREEN + "  [✓] Temporal cutoff deadlines updated!" + Color.RESET);
                ConsoleUtils.readLineRaw();
            } else if (ch == 4) {
                boolean cur = TemporalAuthorizationService.isEmergencyOverride24x7();
                TemporalAuthorizationService.setEmergencyOverride(!cur);
                System.out.println(Color.GREEN + "  [✓] Emergency 24/7 Override is now "
                        + (!cur ? Color.RED + "ENABLED (TRBAC Restrictions Bypassed)" : Color.GREEN + "DISABLED (TRBAC Enforced)") + Color.RESET);
                ConsoleUtils.readLineRaw();
            } else {
                break;
            }
        }
    }

    // ── Helper Lookup Methods ───────────────────────────────────────────
    private Bus findBus(String busId) {
        for (Bus b : buses) {
            if (b.busId.equalsIgnoreCase(busId)) return b;
        }
        return new Bus(busId, "Express Service", "AC Seater", "Origin", "Destination", "08:00 AM", "04:00 PM", 500.0, 40);
    }

    private User findUser(String username) {
        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) return u;
        }
        return null;
    }

    private Booking findBookingById(String bookingId) {
        for (Booking bk : bookings) {
            if (bk.bookingId.equalsIgnoreCase(bookingId)) return bk;
        }
        return null;
    }
}
