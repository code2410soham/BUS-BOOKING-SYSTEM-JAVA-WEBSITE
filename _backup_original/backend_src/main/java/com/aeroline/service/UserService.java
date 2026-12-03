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
    public AuthResult authenticate(String username, String rawPassword) {
        List<User> users = dataStore.loadUsers();
        User user = null;
        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) { user = u; break; }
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

    public User register(String username, String rawPassword, String fullName,
                         String phone, String email) {
        List<User> users = dataStore.loadUsers();

        // Check duplicate username
        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) return null;
        }

        User newUser = new User(username, AerolineSecurityManager.hashPassword(rawPassword),
                fullName, phone, email, "CUSTOMER");
        users.add(newUser);
        dataStore.saveUsers(users);
        return newUser;
    }

    public boolean updateProfile(String username, String fullName, String phone, String email) {
        List<User> users = dataStore.loadUsers();
        for (User u : users) {
            if (u.username.equalsIgnoreCase(username)) {
                if (fullName != null) u.fullName = fullName;
                if (phone    != null) u.phone    = phone;
                if (email    != null) u.email    = email;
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
