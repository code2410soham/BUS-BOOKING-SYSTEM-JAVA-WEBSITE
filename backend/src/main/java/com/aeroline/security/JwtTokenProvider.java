package com.aeroline.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class JwtTokenProvider {

    private final SecretKey key;
    private final long expirationMs;
    private final long refreshExpirationMs;
    private final Map<String, Long> usedResetTokens = new ConcurrentHashMap<>();
    private JdbcTemplate jdbc;

    @Autowired(required = false)
    public void setJdbcTemplate(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public JwtTokenProvider(
            @Value("${aeroline.jwt.secret}") String secret,
            @Value("${aeroline.jwt.expiration-ms:900000}") long expirationMs,
            @Value("${aeroline.jwt.refresh-expiration-ms:604800000}") long refreshExpirationMs) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    public String generateAccessToken(String username, String role) {
        return Jwts.builder()
                .subject(username)
                .claim("role", role)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMs))
                .signWith(key)
                .compact();
    }

    public String generateRefreshToken(String username) {
        return Jwts.builder()
                .subject(username)
                .claim("type", "refresh")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + refreshExpirationMs))
                .signWith(key)
                .compact();
    }

    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean validateToken(String token) {
        try {
            parseToken(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    public String getUsernameFromToken(String token) {
        return parseToken(token).getSubject();
    }

    public String getRoleFromToken(String token) {
        return (String) parseToken(token).get("role");
    }

    /** Generates a 15-minute single-use reset token whose subject is the user's email address. */
    public String generateResetToken(String email) {
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(email)
                .claim("type", "reset")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 900_000L)) // 15 min
                .signWith(key)
                .compact();
    }

    /**
     * Validates a reset token and returns the email (subject) without consuming it.
     * Throws JwtException if invalid, expired, or already used.
     */
    public String getEmailFromResetToken(String token) {
        Claims claims = parseToken(token);
        if (!"reset".equals(claims.get("type"))) {
            throw new JwtException("Not a reset token");
        }
        String jti = claims.getId();
        if (jti != null) {
            if (usedResetTokens.containsKey(jti)) {
                throw new JwtException("Reset token already used");
            }
            if (jdbc != null) {
                Integer cnt = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM used_reset_tokens WHERE jti = ?", Integer.class, jti);
                if (cnt != null && cnt > 0) {
                    throw new JwtException("Reset token already used");
                }
            }
        }
        return claims.getSubject();
    }

    /**
     * Atomically validates and consumes a single-use reset token (persisted in PostgreSQL).
     */
    public String consumeResetToken(String token) {
        Claims claims = parseToken(token);
        if (!"reset".equals(claims.get("type"))) {
            throw new JwtException("Not a reset token");
        }
        String jti = claims.getId();
        long now = System.currentTimeMillis();
        usedResetTokens.entrySet().removeIf(e -> e.getValue() < now);
        if (jti != null) {
            Long prev = usedResetTokens.putIfAbsent(jti, claims.getExpiration().getTime());
            if (prev != null) {
                throw new JwtException("Reset token already used");
            }
            if (jdbc != null) {
                jdbc.update("DELETE FROM used_reset_tokens WHERE expires_at < ?", now);
                Integer cnt = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM used_reset_tokens WHERE jti = ?", Integer.class, jti);
                if (cnt != null && cnt > 0) {
                    throw new JwtException("Reset token already used");
                }
                jdbc.update("INSERT INTO used_reset_tokens (jti, expires_at) VALUES (?,?)",
                        jti, claims.getExpiration().getTime());
            }
        }
        return claims.getSubject();
    }
}
