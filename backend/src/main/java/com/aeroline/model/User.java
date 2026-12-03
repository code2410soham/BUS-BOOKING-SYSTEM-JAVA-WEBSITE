package com.aeroline.model;

/**
 * User – preserved from original User.java.
 */
public class User {
    public String username       = "";
    public String passwordHash   = "";
    public String fullName       = "";
    public String phone          = "";
    public String email          = "";
    public String role           = ""; // ADMIN | OPERATOR | CUSTOMER
    public int    failedAttempts = 0;
    public long   lockoutUntil   = 0L;
    public String  createdAt      = "";
    public String  lastLogin      = "";
    public boolean emailVerified  = false;
    public String  address        = "";

    public User() {}

    public User(String username, String passwordHash, String fullName,
                String phone, String email, String role) {
        this.username     = username;
        this.passwordHash = passwordHash;
        this.fullName     = fullName;
        this.phone        = phone;
        this.email        = email;
        this.role         = role;
        this.createdAt    = java.time.LocalDateTime.now()
            .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }
}
