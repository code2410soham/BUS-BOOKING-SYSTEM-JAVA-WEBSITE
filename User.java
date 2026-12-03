/**
 * User — represents any system user (ADMIN, OPERATOR, CUSTOMER).
 */
public class User {
    public String username       = "";
    public String passwordHash   = "";
    public String fullName       = "";
    public String phone          = "";
    public String email          = "";
    public String role           = ""; // ADMIN | OPERATOR | CUSTOMER
    public int    failedAttempts = 0;
    public long   lockoutUntil   = 0L; // epoch ms; 0 = not locked
    public String createdAt      = "";
    public String lastLogin      = "";

    public User() {}

    public User(String username, String passwordHash, String fullName,
                String phone, String email, String role) {
        this.username     = username;
        this.passwordHash = passwordHash;
        this.fullName     = fullName;
        this.phone        = phone;
        this.email        = email;
        this.role         = role;
        this.createdAt    = ConsoleUtils.getCurrentTimestamp();
    }

    // Convenience constructor matching old 5-arg signature (backward compat)
    public User(String username, String passwordHash, String fullName,
                String phone, String role) {
        this(username, passwordHash, fullName, phone, "", role);
    }
}
