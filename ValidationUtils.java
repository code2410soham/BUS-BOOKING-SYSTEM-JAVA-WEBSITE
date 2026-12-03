import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * ValidationUtils — centralised input and data validation.
 * No external dependencies.
 */
public class ValidationUtils {

    private static final Pattern EMAIL_PATTERN =
        Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private static final Pattern PHONE_PATTERN =
        Pattern.compile("^\\+?[0-9]{10,15}$");

    private static final Pattern NAME_PATTERN =
        Pattern.compile("^[A-Za-z][A-Za-z .'-]{1,59}$");

    private static final Pattern BUS_ID_PATTERN =
        Pattern.compile("^[A-Za-z0-9]([A-Za-z0-9\\-]{0,13}[A-Za-z0-9])?$");

    private static final Pattern PNR_PATTERN =
        Pattern.compile("^PNR-\\d{8}-\\d{5}$");

    private static final Pattern SPECIAL_CHAR_PATTERN =
        Pattern.compile("[^A-Za-z0-9]");

    // ------------------------------------------------------------------ //
    //  Email
    // ------------------------------------------------------------------ //

    public static boolean isValidEmail(String email) {
        if (email == null || email.isEmpty()) return false;
        return EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    // ------------------------------------------------------------------ //
    //  Phone
    // ------------------------------------------------------------------ //

    public static boolean isValidPhone(String phone) {
        if (phone == null || phone.isEmpty()) return false;
        return PHONE_PATTERN.matcher(phone.trim()).matches();
    }

    // ------------------------------------------------------------------ //
    //  Name
    // ------------------------------------------------------------------ //

    public static boolean isValidName(String name) {
        if (name == null || name.trim().isEmpty()) return false;
        return NAME_PATTERN.matcher(name.trim()).matches();
    }

    // ------------------------------------------------------------------ //
    //  Password Strength
    // ------------------------------------------------------------------ //

    /**
     * Returns "" if the password is strong, or a human-readable failure reason.
     */
    public static String getPasswordStrengthMessage(String password) {
        if (password == null || password.length() < 8) {
            return "Password must be at least 8 characters long.";
        }
        boolean hasUpper   = false;
        boolean hasLower   = false;
        boolean hasDigit   = false;
        boolean hasSpecial = false;

        for (char c : password.toCharArray()) {
            if (Character.isUpperCase(c))                       hasUpper   = true;
            else if (Character.isLowerCase(c))                  hasLower   = true;
            else if (Character.isDigit(c))                      hasDigit   = true;
            else if (!Character.isLetterOrDigit(c))             hasSpecial = true;
        }
        if (!hasUpper)   return "Password must contain at least one uppercase letter.";
        if (!hasLower)   return "Password must contain at least one lowercase letter.";
        if (!hasDigit)   return "Password must contain at least one digit.";
        if (!hasSpecial) return "Password must contain at least one special character (!@#$%^&* etc.).";
        return "";
    }

    public static boolean isStrongPassword(String password) {
        return getPasswordStrengthMessage(password).isEmpty();
    }

    // ------------------------------------------------------------------ //
    //  Date
    // ------------------------------------------------------------------ //

    public static boolean isValidDate(String dateStr) {
        if (dateStr == null || !dateStr.matches("^\\d{4}-\\d{2}-\\d{2}$")) return false;
        try {
            int year = Integer.parseInt(dateStr.substring(0, 4));
            if (year < 2024 || year > 2100) return false;
            LocalDate.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE);
            return true;
        } catch (DateTimeParseException | NumberFormatException e) {
            return false;
        }
    }

    public static boolean isFutureOrToday(String dateStr) {
        if (!isValidDate(dateStr)) return false;
        try {
            LocalDate d = LocalDate.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE);
            return !d.isBefore(LocalDate.now());
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ //
    //  Bus ID
    // ------------------------------------------------------------------ //

    public static boolean isValidBusId(String id) {
        if (id == null || id.isEmpty() || id.length() > 15) return false;
        return BUS_ID_PATTERN.matcher(id).matches();
    }

    // ------------------------------------------------------------------ //
    //  PNR
    // ------------------------------------------------------------------ //

    public static boolean isValidPNR(String pnr) {
        if (pnr == null) return false;
        return PNR_PATTERN.matcher(pnr).matches();
    }

    // ------------------------------------------------------------------ //
    //  Miscellaneous
    // ------------------------------------------------------------------ //

    /** Removes delimiter characters from input. */
    public static String sanitize(String input) {
        if (input == null) return "";
        return input.replace("|", "").replace(":", "").replace(";", "");
    }

    public static boolean isValidAge(int age) {
        return age >= 1 && age <= 120;
    }

    public static boolean isValidFare(double fare) {
        return fare > 0 && fare <= 100_000;
    }

    public static boolean isValidSeatCount(int seats) {
        return seats >= 4 && seats <= 100 && seats % 4 == 0;
    }
}
