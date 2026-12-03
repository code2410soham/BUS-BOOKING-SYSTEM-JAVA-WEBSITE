package com.aeroline.service;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.User;
import com.aeroline.security.AerolineSecurityManager;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Service
public class UserService {

    private final DataStore dataStore;
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public UserService(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    public Optional<User> findByUsername(String username) {
        return dataStore.loadUsers().stream()
                .filter(u -> u.username.equalsIgnoreCase(username))
                .findFirst();
    }

    public List<User> findAll() {
        return dataStore.loadUsers();
    }

    /**
     * Authenticate a user. Returns the user on success, null on failure.
     * Handles PBKDF2 + legacy djb2 migration, account lockout, and failed-attempt tracking.
     */
    public AuthResult authenticate(String usernameOrEmail, String rawPassword) {
        if (usernameOrEmail == null || usernameOrEmail.isBlank() || rawPassword == null) {
            return AuthResult.fail("Username/email and password are required.");
        }
        String key = usernameOrEmail.trim();
        List<User> users = dataStore.loadUsers();
        User user = null;
        for (User u : users) {
            if (u.username.equalsIgnoreCase(key)
                    || (u.email != null && !u.email.isBlank() && u.email.equalsIgnoreCase(key))) {
                user = u;
                break;
            }
        }

        if (user == null) {
            return AuthResult.fail("Invalid username or password.");
        }

        if (AerolineSecurityManager.checkAccountLocked(user.lockoutUntil)) {
            long secs = AerolineSecurityManager.getLockoutRemainingSeconds(user.lockoutUntil);
            return AuthResult.fail("Account locked. Try again in " + secs + " seconds.");
        }

        boolean valid = AerolineSecurityManager.verifyPassword(rawPassword, user.passwordHash);

        if (!valid) {
            user.failedAttempts++;
            if (user.failedAttempts >= AerolineSecurityManager.MAX_FAILED_ATTEMPTS) {
                user.lockoutUntil = AerolineSecurityManager.computeLockoutUntil();
                user.failedAttempts = 0;
            }
            dataStore.saveUsers(users);
            return AuthResult.fail("Invalid username or password.");
        }

        // Successful login: migrate legacy hash if needed
        if (AerolineSecurityManager.isLegacyHash(user.passwordHash)) {
            user.passwordHash = AerolineSecurityManager.hashPassword(rawPassword);
        }
        user.failedAttempts = 0;
        user.lockoutUntil   = 0L;
        user.lastLogin      = LocalDateTime.now().format(FMT);
        dataStore.saveUsers(users);

        return AuthResult.success(user);
    }

    public boolean isEmailTakenByOther(String email, String excludeUsername) {
        if (email == null || email.isBlank()) return false;
        String norm = email.trim();
        return dataStore.loadUsers().stream()
                .anyMatch(u -> u.email != null && !u.email.isBlank()
                        && u.email.equalsIgnoreCase(norm)
                        && (excludeUsername == null || !u.username.equalsIgnoreCase(excludeUsername)));
    }

    public User register(String username, String rawPassword, String fullName,
                         String phone, String email) {
        List<User> users = dataStore.loadUsers();

        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) return null;
        }

        String cleanEmail = email != null ? email.trim() : "";
        User newUser = new User(username, AerolineSecurityManager.hashPassword(rawPassword),
                fullName, phone, cleanEmail, "CUSTOMER");
        newUser.emailVerified = false;
        users.add(newUser);
        dataStore.saveUsers(users);
        return newUser;
    }

    public boolean updateProfile(String username, String fullName, String phone, String address) {
        List<User> users = dataStore.loadUsers();
        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) {
                if (fullName != null && !fullName.isBlank()) u.fullName = fullName.trim();
                if (phone    != null && !phone.isBlank())    u.phone    = phone.trim();
                if (address  != null)                        u.address  = address.trim();
                dataStore.saveUsers(users);
                return true;
            }
        }
        return false;
    }

    public boolean verifyAndSetEmail(String username, String newEmail) {
        if (newEmail == null || newEmail.isBlank()) return false;
        String clean = newEmail.trim().toLowerCase();
        if (isEmailTakenByOther(clean, username)) return false;
        List<User> users = dataStore.loadUsers();
        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) {
                u.email = clean;
                u.emailVerified = true;
                dataStore.saveUsers(users);
                return true;
            }
        }
        return false;
    }

    public boolean changePassword(String username, String oldRaw, String newRaw) {
        List<User> users = dataStore.loadUsers();
        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) {
                if (!AerolineSecurityManager.verifyPassword(oldRaw, u.passwordHash)) return false;
                u.passwordHash = AerolineSecurityManager.hashPassword(newRaw);
                dataStore.saveUsers(users);
                return true;
            }
        }
        return false;
    }

    public boolean adminResetPassword(String username, String newRaw) {
        List<User> users = dataStore.loadUsers();
        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) {
                u.passwordHash   = AerolineSecurityManager.hashPassword(newRaw);
                u.failedAttempts = 0;
                u.lockoutUntil   = 0L;
                dataStore.saveUsers(users);
                return true;
            }
        }
        return false;
    }

    public boolean adminUnlockUser(String username) {
        List<User> users = dataStore.loadUsers();
        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) {
                u.failedAttempts = 0;
                u.lockoutUntil   = 0L;
                dataStore.saveUsers(users);
                return true;
            }
        }
        return false;
    }

    public boolean adminLockUser(String username) {
        List<User> users = dataStore.loadUsers();
        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) {
                u.lockoutUntil = System.currentTimeMillis() + (100L * 365 * 24 * 60 * 60 * 1000);
                dataStore.saveUsers(users);
                return true;
            }
        }
        return false;
    }

    public boolean adminUpdateRole(String username, String newRole) {
        if (newRole == null) return false;
        String norm = newRole.trim().toUpperCase();
        if (!norm.equals("ADMIN") && !norm.equals("OPERATOR") && !norm.equals("CUSTOMER")) {
            return false;
        }
        List<User> users = dataStore.loadUsers();
        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) {
                u.role = norm;
                dataStore.saveUsers(users);
                return true;
            }
        }
        return false;
    }

    public User adminCreateUser(String username, String rawPassword, String fullName,
                                String phone, String email, String role) {
        List<User> users = dataStore.loadUsers();
        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) return null;
        }
        User newUser = new User(username, AerolineSecurityManager.hashPassword(rawPassword),
                fullName, phone, email, role.toUpperCase());
        users.add(newUser);
        dataStore.saveUsers(users);
        return newUser;
    }

    public record AuthResult(boolean success, User user, String message) {
        static AuthResult success(User u) { return new AuthResult(true, u, ""); }
        static AuthResult fail(String msg) { return new AuthResult(false, null, msg); }
    }
}
