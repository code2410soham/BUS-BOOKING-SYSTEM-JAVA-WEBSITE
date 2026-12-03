import java.util.*;

/**
 * ReportService — console reports and dashboards for all roles.
 */
public class ReportService {

    // ── Admin Dashboard ───────────────────────────────────────────────

    public static void printAdminDashboard(
            List<User> users, List<Bus> buses,
            List<Booking> bookings, List<Payment> payments,
            List<CancellationRecord> cancels, List<WhatsAppDelivery> deliveries) {

        ConsoleUtils.printSectionHeader("PLATFORM METRICS & ANALYTICS");

        int activeBuses    = 0, inactiveBuses = 0;
        for (Bus b : buses) {
            if ("ACTIVE".equalsIgnoreCase(b.status)) activeBuses++; else inactiveBuses++;
        }

        int confirmed = 0, cancelled = 0, pending = 0;
        double grossRevenue = 0;
        for (Booking bk : bookings) {
            switch (bk.status) {
                case "BOOKED":    confirmed++; grossRevenue += bk.farePaid; break;
                case "CANCELLED": cancelled++; break;
                default:          pending++;   break;
            }
        }

        int pendingPayments = 0;
        for (Payment p : payments) if ("PENDING".equals(p.status)) pendingPayments++;

        double cancelPenalties = 0;
        for (CancellationRecord cr : cancels) cancelPenalties += (cr.originalFare - cr.refundAmount);

        int failedWA = 0;
        for (WhatsAppDelivery d : deliveries) if ("FAILED".equals(d.status)) failedWA++;

        System.out.println(Color.WHITE + "  Total Users        : " + Color.CYAN  + users.size() + Color.RESET);
        System.out.println(Color.WHITE + "  Total Buses        : " + Color.CYAN
                + buses.size() + " (" + Color.GREEN + activeBuses + " active"
                + Color.RESET + " / " + Color.RED + inactiveBuses + " inactive" + Color.RESET + ")");
        System.out.println("  " + "─".repeat(54));
        System.out.println(Color.WHITE + "  Total Bookings     : " + Color.CYAN  + bookings.size() + Color.RESET);
        System.out.println(Color.WHITE + "  Confirmed          : " + Color.GREEN + confirmed + Color.RESET);
        System.out.println(Color.WHITE + "  Cancelled          : " + Color.RED   + cancelled + Color.RESET);
        System.out.println(Color.WHITE + "  Pending            : " + Color.YELLOW + pending  + Color.RESET);
        System.out.println("  " + "─".repeat(54));
        System.out.printf (Color.WHITE + "  Gross Revenue      : " + Color.GREEN + "Rs. %.2f%n" + Color.RESET, grossRevenue);
        System.out.printf (Color.WHITE + "  Cancel Penalties   : " + Color.YELLOW + "Rs. %.2f%n" + Color.RESET, cancelPenalties);
        System.out.printf (Color.WHITE + "  Net Revenue        : " + Color.GREEN + "Rs. %.2f%n" + Color.RESET, grossRevenue + cancelPenalties);
        System.out.println("  " + "─".repeat(54));
        System.out.println(Color.WHITE + "  Pending Payments   : " + Color.YELLOW + pendingPayments + Color.RESET);
        System.out.println(Color.WHITE + "  Failed WA Deliveries: " + Color.RED  + failedWA + Color.RESET);
    }

    // ── Bus-wise Report ───────────────────────────────────────────────

    public static void printBusWiseReport(List<Bus> buses, List<Booking> bookings) {
        ConsoleUtils.printSectionHeader("BUS-WISE BOOKING REPORT");
        System.out.println("  " + "─".repeat(70));
        System.out.println("  " + String.format("%-10s %-22s %-15s %s", "Bus ID", "Route", "Booked Seats", "Revenue (Rs.)"));
        System.out.println("  " + "─".repeat(70));
        for (Bus b : buses) {
            int seats = 0; double rev = 0;
            for (Booking bk : bookings) {
                if (bk.busId.equals(b.busId) && "BOOKED".equals(bk.status)) {
                    seats += bk.seatNumbers.size();
                    rev   += bk.farePaid;
                }
            }
            System.out.printf("  %-10s %-22s %-15d %.2f%n",
                    b.busId, (b.source + "→" + b.destination), seats, rev);
        }
        System.out.println("  " + "─".repeat(70));
    }

    // ── Operator Dashboard ────────────────────────────────────────────

    public static void printOperatorDashboard(List<Booking> bookings, List<Bus> buses) {
        ConsoleUtils.printSectionHeader("BOOKING OPERATOR DASHBOARD");
        String today = ConsoleUtils.getCurrentDate();
        int todayBk = 0, upcoming = 0, pendingPay = 0;
        for (Booking bk : bookings) {
            if ("BOOKED".equals(bk.status)) {
                if (bk.date.equals(today))                    todayBk++;
                if (bk.date.compareTo(today) > 0)             upcoming++;
                if ("PENDING".equals(bk.paymentStatus))       pendingPay++;
            }
        }
        System.out.println(Color.WHITE + "  Today's Bookings   : " + Color.GREEN  + todayBk  + Color.RESET);
        System.out.println(Color.WHITE + "  Upcoming Journeys  : " + Color.CYAN   + upcoming  + Color.RESET);
        System.out.println(Color.WHITE + "  Pending Payments   : " + Color.YELLOW + pendingPay + Color.RESET);
    }

    // ── Passenger Dashboard ───────────────────────────────────────────

    public static void printPassengerDashboard(
            String username, List<Booking> bookings,
            List<Bus> buses, List<CancellationRecord> cancels) {

        ConsoleUtils.printSectionHeader("MY TRAVEL DASHBOARD");
        String today = ConsoleUtils.getCurrentDate();
        int upcoming = 0, total = 0, cancelCount = 0;
        double totalSpent = 0;
        for (Booking bk : bookings) {
            if (!bk.username.equals(username)) continue;
            total++;
            if ("BOOKED".equals(bk.status)) {
                totalSpent += bk.farePaid;
                if (bk.date.compareTo(today) >= 0) upcoming++;
            }
        }
        for (CancellationRecord cr : cancels) {
            if (cr.username.equals(username)) cancelCount++;
        }
        int loyalty = (int)(totalSpent / 100.0);
        String tier = loyalty >= 500 ? "Platinum" : loyalty >= 200 ? "Gold"
                    : loyalty >= 100 ? "Silver" : "Bronze";

        System.out.println(Color.WHITE + "  Total Bookings     : " + Color.CYAN   + total      + Color.RESET);
        System.out.println(Color.WHITE + "  Upcoming Journeys  : " + Color.GREEN  + upcoming   + Color.RESET);
        System.out.println(Color.WHITE + "  Cancellations      : " + Color.RED    + cancelCount + Color.RESET);
        System.out.printf (Color.WHITE + "  Total Spent        : " + Color.GREEN  + "Rs. %.2f%n" + Color.RESET, totalSpent);
        System.out.println(Color.WHITE + "  Loyalty Points     : " + Color.YELLOW + loyalty + " pts (" + tier + ")" + Color.RESET);
    }

    // ── Cancellation Report ───────────────────────────────────────────

    public static void printCancellationReport(List<CancellationRecord> cancels) {
        ConsoleUtils.printSectionHeader("CANCELLATION & REFUND REPORT");
        if (cancels.isEmpty()) {
            System.out.println(Color.BRIGHT_BLACK + "  No cancellations recorded." + Color.RESET);
            return;
        }
        System.out.println("  " + "─".repeat(90));
        System.out.println("  " + String.format("%-12s %-12s %-12s %-12s %-12s %-12s",
                "CancelRef","BookingID","Username","OrigFare","Refund","RefundStatus"));
        System.out.println("  " + "─".repeat(90));
        for (CancellationRecord cr : cancels) {
            String status = "PROCESSED".equals(cr.refundStatus) ? Color.GREEN + cr.refundStatus + Color.RESET
                          : "REJECTED".equals(cr.refundStatus)  ? Color.RED   + cr.refundStatus + Color.RESET
                          :                                        Color.YELLOW + cr.refundStatus + Color.RESET;
            System.out.printf("  %-12s %-12s %-12s %-12.2f %-12.2f %s%n",
                    cr.cancelRef, cr.bookingId, cr.username,
                    cr.originalFare, cr.refundAmount, status);
        }
        System.out.println("  " + "─".repeat(90));
    }

    // ── WhatsApp Delivery Report ──────────────────────────────────────

    public static void printWhatsAppDeliveryReport(List<WhatsAppDelivery> deliveries) {
        ConsoleUtils.printSectionHeader("WHATSAPP DELIVERY REPORT");
        if (deliveries.isEmpty()) {
            System.out.println(Color.BRIGHT_BLACK + "  No delivery records found." + Color.RESET);
            return;
        }
        System.out.println("  " + "─".repeat(85));
        System.out.println("  " + String.format("%-14s %-12s %-18s %-10s %-8s %s",
                "DeliveryID","BookingID","Phone","Status","Attempts","Last Attempt"));
        System.out.println("  " + "─".repeat(85));
        for (WhatsAppDelivery d : deliveries) {
            String status = "SENT".equals(d.status)    ? Color.GREEN  + d.status + Color.RESET
                          : "FAILED".equals(d.status)  ? Color.RED    + d.status + Color.RESET
                          : "PENDING".equals(d.status) ? Color.YELLOW + d.status + Color.RESET
                          :                              Color.BRIGHT_BLACK + d.status + Color.RESET;
            System.out.printf("  %-14s %-12s %-18s %-19s %-8d %s%n",
                    d.deliveryId, d.bookingId, d.phone, status, d.attemptCount,
                    d.lastAttempt.length() > 10 ? d.lastAttempt.substring(0,10) : d.lastAttempt);
        }
        System.out.println("  " + "─".repeat(85));
    }

    // ── Revenue by Month ──────────────────────────────────────────────

    public static void printMonthlyRevenue(List<Booking> bookings) {
        ConsoleUtils.printSectionHeader("MONTHLY REVENUE BREAKDOWN");
        Map<String, Double> monthly = new TreeMap<>();
        for (Booking bk : bookings) {
            if (!"BOOKED".equals(bk.status)) continue;
            String month = bk.date.length() >= 7 ? bk.date.substring(0, 7) : "Unknown";
            monthly.merge(month, bk.farePaid, Double::sum);
        }
        if (monthly.isEmpty()) {
            System.out.println(Color.BRIGHT_BLACK + "  No revenue data available." + Color.RESET);
            return;
        }
        System.out.println("  " + "─".repeat(40));
        System.out.println("  " + String.format("%-12s %s", "Month", "Revenue (Rs.)"));
        System.out.println("  " + "─".repeat(40));
        for (Map.Entry<String, Double> e : monthly.entrySet()) {
            System.out.printf("  %-12s %.2f%n", e.getKey(), e.getValue());
        }
        System.out.println("  " + "─".repeat(40));
    }
}
