package com.aeroline.service;

import com.aeroline.model.AuditLog;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * AuditService — persists timestamped user activity & security audit logs
 * in PostgreSQL (audit_logs table).
 */
@Service
public class AuditService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final JdbcTemplate jdbc;

    @Autowired
    public AuditService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void log(String username, String role, String action, String details) {
        String ts = LocalDateTime.now().format(FMT);
        String cleanDetails = details == null ? "" : details.replace("\n", " ").replace("\r", "");
        jdbc.update(
                "INSERT INTO audit_logs (created_at, username, role, action, details) VALUES (?,?,?,?,?)",
                ts, safe(username), safe(role), safe(action), cleanDetails);
    }

    public List<AuditLog> getRecentLogs(int limit) {
        int lim = limit > 0 ? limit : 200;
        return jdbc.query(
                "SELECT created_at, username, role, action, details FROM audit_logs ORDER BY id DESC LIMIT ?",
                (rs, rowNum) -> new AuditLog(
                        rs.getString("created_at"),
                        rs.getString("username"),
                        rs.getString("role"),
                        rs.getString("action"),
                        rs.getString("details")
                ),
                lim);
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }
}
