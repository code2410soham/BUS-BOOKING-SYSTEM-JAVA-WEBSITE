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
                    .body(Map.of("error", "This account has role " + user.role
                            + ". Please sign in using the " + user.role + " login tab."));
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

        User user = userService.register(req.username(), req.password(),
                req.fullName(), req.phone(), req.email());
        if (user == null) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Username already exists."));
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
        boolean ok = userService.changePassword(auth.getName(), req.oldPassword(), req.newPassword());
        if (!ok) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Current password is incorrect."));
        }
        return ResponseEntity.ok(Map.of("message", "Password changed successfully."));
    }

    // PUT /api/auth/profile
    @PutMapping("/profile")
    public ResponseEntity<?> updateProfile(@RequestBody ProfileRequest req,
                                            Authentication auth) {
        boolean ok = userService.updateProfile(auth.getName(), req.fullName(), req.phone(), req.email());
        return ok ? ResponseEntity.ok(Map.of("message", "Profile updated."))
                  : ResponseEntity.status(HttpStatus.NOT_FOUND).build();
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
            EmailService.OtpResult result = emailService.sendForgotPasswordOtp(req.email());
            if (result == EmailService.OtpResult.RATE_LIMITED) {
                return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                        .body(Map.of("error", "An OTP was already sent recently. Please wait 2 minutes before retrying."));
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

        // Validate the reset token
        String email;
        try {
            email = jwtTokenProvider.getEmailFromResetToken(req.resetToken());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid or expired reset token."));
        }

        if (!isStrongPassword(req.newPassword())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Password must be at least 8 chars with upper, lower, digit and special char."));
        }

        // Find user by email and reset password
        boolean updated = userService.findAll().stream()
                .filter(u -> email.equalsIgnoreCase(u.email))
                .findFirst()
                .map(u -> userService.adminResetPassword(u.username, req.newPassword()))
                .orElse(false);

        if (!updated) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "No account found for this email."));
        }

        return ResponseEntity.ok(Map.of("message", "Password reset successfully. You can now log in."));
    }

    // ─────────────────────────── Helpers ────────────────────────────────────────

    private Map<String, Object> sanitizedUser(User u) {
        return Map.of(
                "username",  u.username,
                "fullName",  u.fullName,
                "phone",     u.phone,
                "email",     u.email != null ? u.email : "",
                "role",      u.role,
                "createdAt", u.createdAt,
                "lastLogin", u.lastLogin
        );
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
    public record RegisterRequest(@NotBlank String username, @NotBlank String password,
                                   @NotBlank String fullName,  @NotBlank String phone,
                                   String email) {}
    public record ChangePasswordRequest(String oldPassword, String newPassword) {}
    public record ProfileRequest(String fullName, String phone, String email) {}
    public record ForgotPasswordRequest(String email) {}
    public record VerifyOtpRequest(String email, String otp) {}
    public record ResetPasswordRequest(String resetToken, String newPassword) {}
}
