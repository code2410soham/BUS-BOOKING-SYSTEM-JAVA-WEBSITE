package com.aeroline.controller;

import com.aeroline.datastore.OtpStore;
import com.aeroline.model.User;
import com.aeroline.security.AerolineSecurityManager;
import com.aeroline.security.JwtTokenProvider;
import com.aeroline.service.AuditService;
import com.aeroline.service.EmailService;
import com.aeroline.service.TemporalService;
import com.aeroline.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService      userService;
    private final JwtTokenProvider jwtTokenProvider;
    private final EmailService     emailService;
    private final OtpStore         otpStore;
    private final AuditService     auditService;

    public AuthController(UserService userService, JwtTokenProvider jwtTokenProvider,
                          EmailService emailService, OtpStore otpStore, AuditService auditService) {
        this.userService      = userService;
        this.jwtTokenProvider = jwtTokenProvider;
        this.emailService     = emailService;
        this.otpStore         = otpStore;
        this.auditService     = auditService;
    }

    // POST /api/auth/login
    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest req) {
        UserService.AuthResult result = userService.authenticate(req.username(), req.password());
        if (!result.success()) {
            auditService.log(req.username(), "UNKNOWN", "LOGIN_FAILED", result.message());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", result.message()));
        }
        User user = result.user();
        if (req.expectedRole() != null && !req.expectedRole().isBlank()
                && !user.role.equalsIgnoreCase(req.expectedRole())) {
            auditService.log(user.username, user.role, "LOGIN_ROLE_MISMATCH",
                    "Attempted portal: " + req.expectedRole());
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of(
                            "error", "This account has role " + user.role
                                    + ". Please sign in using the " + user.role + " login tab.",
                            "actualRole", user.role
                    ));
        }
        if ("OPERATOR".equalsIgnoreCase(user.role)) {
            TemporalService.CutoffResult opWindow = TemporalService.isRoleAuthorizedNow("OPERATOR");
            if (!opWindow.allowed()) {
                auditService.log(user.username, user.role, "LOGIN_BLOCKED_TRBAC", opWindow.reason());
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(Map.of("error", opWindow.reason()));
            }
        }
        auditService.log(user.username, user.role, "LOGIN_SUCCESS", "Authenticated via web portal");
        String accessToken  = jwtTokenProvider.generateAccessToken(user.username, user.role);
        String refreshToken = jwtTokenProvider.generateRefreshToken(user.username);
        return ResponseEntity.ok(Map.of(
                "accessToken",  accessToken,
                "refreshToken", refreshToken,
                "user", sanitizedUser(user)
        ));
    }

    // GET /api/auth/operator-window (public read-only shift status)
    @GetMapping("/operator-window")
    public ResponseEntity<?> operatorWindow() {
        Map<String, Object> snap = TemporalService.getPolicySnapshot();
        return ResponseEntity.ok(Map.of(
                "operatorWindowActive", snap.get("operatorWindowActive"),
                "operatorStartHour", snap.get("operatorStartHour"),
                "operatorStartMinute", snap.get("operatorStartMinute"),
                "operatorEndHour", snap.get("operatorEndHour"),
                "operatorEndMinute", snap.get("operatorEndMinute"),
                "emergencyOverride24x7", snap.get("emergencyOverride24x7")
        ));
    }

    // POST /api/auth/refresh
    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@RequestBody RefreshRequest req) {
        if (req.refreshToken() == null || req.refreshToken().isBlank()
                || !jwtTokenProvider.validateToken(req.refreshToken())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid or expired refresh token."));
        }
        String username = jwtTokenProvider.getUsernameFromToken(req.refreshToken());
        return userService.findByUsername(username)
                .map(user -> {
                    String newAccess = jwtTokenProvider.generateAccessToken(user.username, user.role);
                    return ResponseEntity.ok(Map.of(
                            "accessToken", newAccess,
                            "user", sanitizedUser(user)
                    ));
                })
                .orElse(ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("error", "User not found.")));
    }

    // POST /api/auth/logout
    @PostMapping("/logout")
    public ResponseEntity<?> logout(Authentication auth) {
        if (auth != null) {
            String role = auth.getAuthorities().stream()
                    .map(a -> a.getAuthority().replace("ROLE_", ""))
                    .findFirst().orElse("CUSTOMER");
            auditService.log(auth.getName(), role, "LOGOUT", "User signed out");
        }
        return ResponseEntity.ok(Map.of("message", "Logged out."));
    }

    // POST /api/auth/register
    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest req) {
        if (!isStrongPassword(req.password())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Password must be at least 8 chars with upper, lower, digit and special char."));
        }
        if (req.email() != null && !req.email().isBlank()
                && userService.isEmailTakenByOther(req.email(), null)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "An account with this email already exists."));
        }

        User user = userService.register(req.username(), req.password(),
                req.fullName(), req.phone(), req.email());
        if (user == null) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Username already exists."));
        }
        if (user.email != null && !user.email.isBlank() && emailService.isSmtpConfigured()) {
            emailService.sendAsync(() ->
                    emailService.sendEmailVerificationOtp(user.email, "Registration Email Verification"));
        }

        String accessToken  = jwtTokenProvider.generateAccessToken(user.username, user.role);
        String refreshToken = jwtTokenProvider.generateRefreshToken(user.username);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "accessToken",  accessToken,
                "refreshToken", refreshToken,
                "user", sanitizedUser(user)
        ));
    }

    // GET /api/auth/me
    @GetMapping("/me")
    public ResponseEntity<?> me(Authentication auth) {
        return userService.findByUsername(auth.getName())
                .map(u -> ResponseEntity.ok(sanitizedUser(u)))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    // POST /api/auth/change-password
    @PostMapping("/change-password")
    public ResponseEntity<?> changePassword(@RequestBody ChangePasswordRequest req,
                                              Authentication auth) {
        if (!isStrongPassword(req.newPassword())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Password must be at least 8 chars with upper, lower, digit and special char."));
        }
        boolean ok = userService.changePassword(auth.getName(), req.oldPassword(), req.newPassword());
        if (!ok) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Current password is incorrect."));
        }
        auditService.log(auth.getName(), "USER", "PASSWORD_CHANGED", "Password updated via Profile");
        userService.findByUsername(auth.getName())
                .ifPresent(u -> emailService.sendAsync(() -> emailService.sendPasswordResetConfirmation(u)));
        return ResponseEntity.ok(Map.of("message", "Password changed successfully."));
    }

    // PUT /api/auth/profile
    @PutMapping("/profile")
    public ResponseEntity<?> updateProfile(@RequestBody ProfileRequest req,
                                            Authentication auth) {
        if (auth == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (req.fullName() != null && req.fullName().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Full name cannot be blank."));
        }
        if (req.phone() != null && req.phone().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Phone cannot be blank."));
        }
        boolean ok = userService.updateProfile(auth.getName(), req.fullName(), req.phone(), req.address());
        if (!ok) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        String role = auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", ""))
                .findFirst().orElse("CUSTOMER");
        auditService.log(auth.getName(), role, "PROFILE_UPDATED", "Updated personal/contact details");
        return userService.findByUsername(auth.getName())
                .map(u -> ResponseEntity.ok(Map.of("message", "Profile updated.", "user", sanitizedUser(u))))
                .orElse(ResponseEntity.ok(Map.of("message", "Profile updated.")));
    }

    // POST /api/auth/email/send-otp (authenticated – verify new or existing email)
    @PostMapping("/email/send-otp")
    public ResponseEntity<?> sendEmailVerifyOtp(@RequestBody ForgotPasswordRequest req, Authentication auth) {
        if (auth == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        if (req.email() == null || req.email().isBlank() || !req.email().contains("@")) {
            return ResponseEntity.badRequest().body(Map.of("error", "Valid email address is required."));
        }
        String cleanEmail = req.email().trim();
        if (userService.isEmailTakenByOther(cleanEmail, auth.getName())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "This email address is already registered to another account."));
        }
        EmailService.OtpResult result = emailService.sendEmailVerificationOtp(cleanEmail, "Email Address Verification");
        return switch (result) {
            case SENT -> ResponseEntity.ok(Map.of("message", "Verification OTP sent to " + cleanEmail));
            case RATE_LIMITED -> ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of("error", "Please wait before requesting another OTP."));
            case NOT_CONFIGURED -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "SMTP is not configured. Set MAIL_ENABLED=true, SMTP_USERNAME, and SMTP_PASSWORD in .env."));
            default -> ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("error", "Failed to send verification OTP email. Check SMTP settings."));
        };
    }

    // POST /api/auth/email/verify-otp (authenticated – verifies OTP and binds email)
    @PostMapping("/email/verify-otp")
    public ResponseEntity<?> verifyProfileEmailOtp(@RequestBody VerifyOtpRequest req, Authentication auth) {
        if (auth == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        if (req.email() == null || req.otp() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Email and OTP are required."));
        }
        String cleanEmail = req.email().trim();
        if (userService.isEmailTakenByOther(cleanEmail, auth.getName())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "This email address is already registered to another account."));
        }
        EmailService.VerifyResult vr = emailService.verifyOtp(cleanEmail, req.otp());
        if (vr != EmailService.VerifyResult.OK) {
            return switch (vr) {
                case EXPIRED -> ResponseEntity.status(HttpStatus.GONE).body(Map.of("error", "OTP has expired. Please request a new one."));
                case MAX_ATTEMPTS -> ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of("error", "Too many failed attempts. Request a new OTP."));
                default -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid OTP."));
            };
        }
        boolean saved = userService.verifyAndSetEmail(auth.getName(), cleanEmail);
        if (!saved) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Unable to verify email."));
        }
        auditService.log(auth.getName(), "USER", "EMAIL_VERIFIED", cleanEmail);
        return userService.findByUsername(auth.getName())
                .map(u -> ResponseEntity.ok(Map.of("message", "Email verified successfully.", "user", sanitizedUser(u))))
                .orElse(ResponseEntity.ok(Map.of("message", "Email verified successfully.")));
    }

    // ─────────────────────────── Forgot Password / OTP ──────────────────────────

    // GET /api/auth/smtp-status
    @GetMapping("/smtp-status")
    public ResponseEntity<?> smtpStatus() {
        return ResponseEntity.ok(Map.of(
                "configured", emailService.isSmtpConfigured(),
                "status", emailService.isSmtpConfigured() ? "CONFIGURED" : "NOT_CONFIGURED"
        ));
    }

    // POST /api/auth/forgot-password  { "email": "user@example.com" }
    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@RequestBody ForgotPasswordRequest req) {
        if (req.email() == null || req.email().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Email is required."));
        }
        if (!emailService.isSmtpConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of(
                            "smtpConfigured", false,
                            "error", "SMTP is NOT CONFIGURED. Set MAIL_ENABLED=true, SMTP_USERNAME, and SMTP_PASSWORD in .env to enable email OTP."
                    ));
        }

        boolean userExists = userService.findAll().stream()
                .anyMatch(u -> req.email().equalsIgnoreCase(u.email));

        if (userExists) {
            String resetToken = jwtTokenProvider.generateResetToken(req.email().trim());
            EmailService.OtpResult result = emailService.sendForgotPasswordEmail(req.email().trim(), resetToken);
            if (result == EmailService.OtpResult.RATE_LIMITED) {
                return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                        .body(Map.of("error", "An OTP was already sent recently. Please wait before retrying."));
            }
            if (result == EmailService.OtpResult.SEND_FAILED) {
                return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                        .body(Map.of("error", "SMTP delivery failed. Check your SMTP credentials and network."));
            }
        }

        return ResponseEntity.ok(Map.of(
                "smtpConfigured", true,
                "message", "If an account with that email exists, an OTP has been sent."));
    }

    // POST /api/auth/verify-otp  { "email": "...", "otp": "123456" }
    @PostMapping("/verify-otp")
    public ResponseEntity<?> verifyOtp(@RequestBody VerifyOtpRequest req) {
        if (req.email() == null || req.otp() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Email and OTP are required."));
        }

        EmailService.VerifyResult result = emailService.verifyOtp(req.email(), req.otp());
        return switch (result) {
            case OK -> {
                // Issue a short-lived reset token (re-using JWT with RESET_PASSWORD role)
                String resetToken = jwtTokenProvider.generateResetToken(req.email());
                yield ResponseEntity.ok(Map.of("resetToken", resetToken,
                        "message", "OTP verified. Use the reset token to set a new password."));
            }
            case EXPIRED -> ResponseEntity.status(HttpStatus.GONE)
                    .body(Map.of("error", "OTP has expired. Please request a new one."));
            case INVALID -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid OTP."));
            case USED    -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "OTP already used."));
            default      -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "OTP verification failed."));
        };
    }

    // POST /api/auth/reset-password  { "resetToken": "...", "newPassword": "..." }
    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody ResetPasswordRequest req) {
        if (req.resetToken() == null || req.newPassword() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Reset token and new password are required."));
        }

        if (!isStrongPassword(req.newPassword())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Password must be at least 8 chars with upper, lower, digit and special char."));
        }

        // Consume single-use reset token atomically
        String email;
        try {
            email = jwtTokenProvider.consumeResetToken(req.resetToken());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid, expired, or already used reset token."));
        }

        // Find user by email and reset password
        Optional<User> targetOpt = userService.findAll().stream()
                .filter(u -> email.equalsIgnoreCase(u.email))
                .findFirst();

        if (targetOpt.isEmpty() || !userService.adminResetPassword(targetOpt.get().username, req.newPassword())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "No account found for this email."));
        }

        User target = targetOpt.get();
        auditService.log(target.username, target.role, "PASSWORD_RESET_COMPLETED", "Reset via OTP/Link");
        emailService.sendAsync(() -> emailService.sendPasswordResetConfirmation(target));
        return ResponseEntity.ok(Map.of("message", "Password reset successfully. You can now log in."));
    }

    // ─────────────────────────── Helpers ────────────────────────────────────────

    private Map<String, Object> sanitizedUser(User u) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("username",      u.username);
        m.put("fullName",      u.fullName);
        m.put("phone",         u.phone);
        m.put("email",         u.email != null ? u.email : "");
        m.put("emailVerified", u.emailVerified);
        m.put("address",       u.address != null ? u.address : "");
        m.put("role",          u.role);
        m.put("createdAt",     u.createdAt);
        m.put("lastLogin",     u.lastLogin);
        return m;
    }

    private boolean isStrongPassword(String pw) {
        if (pw == null || pw.length() < 8) return false;
        boolean upper = false, lower = false, digit = false, special = false;
        for (char c : pw.toCharArray()) {
            if (Character.isUpperCase(c))             upper   = true;
            else if (Character.isLowerCase(c))        lower   = true;
            else if (Character.isDigit(c))            digit   = true;
            else if (!Character.isLetterOrDigit(c))   special = true;
        }
        return upper && lower && digit && special;
    }

    // ─────────────────────────── Request Records ────────────────────────────────

    public record LoginRequest(@NotBlank String username, @NotBlank String password, String expectedRole) {}
    public record RefreshRequest(String refreshToken) {}
    public record RegisterRequest(@NotBlank String username, @NotBlank String password,
                                   @NotBlank String fullName,  @NotBlank String phone,
                                   String email) {}
    public record ChangePasswordRequest(String oldPassword, String newPassword) {}
    public record ProfileRequest(String fullName, String phone, String address, String email) {}
    public record ForgotPasswordRequest(String email) {}
    public record VerifyOtpRequest(String email, String otp) {}
    public record ResetPasswordRequest(String resetToken, String newPassword) {}
}
