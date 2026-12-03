package com.aeroline.datastore;

import com.aeroline.model.OtpRecord;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * PostgreSQL-backed store for OTP records.
 */
@Component
public class OtpStore {

    private final JdbcTemplate jdbc;

    @Autowired
    public OtpStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Convenience constructor for standalone unit tests without Spring context
    public OtpStore(String ignoredDataDir) {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:unit_otp_" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "sa", "");
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();
        this.jdbc = new JdbcTemplate(ds);
    }

    public List<OtpRecord> load() {
        return jdbc.query(
                "SELECT email, hashed_otp, expires_at, used, created_at, attempts FROM otp_records ORDER BY id ASC",
                (rs, rowNum) -> new OtpRecord(
                        rs.getString("email"),
                        rs.getString("hashed_otp"),
                        rs.getLong("expires_at"),
                        rs.getBoolean("used"),
                        rs.getLong("created_at"),
                        rs.getInt("attempts")
                ));
    }

    @Transactional
    public void save(List<OtpRecord> records) {
        jdbc.update("DELETE FROM otp_records");
        for (OtpRecord r : records) {
            jdbc.update(
                    "INSERT INTO otp_records (email, hashed_otp, expires_at, used, created_at, attempts) VALUES (?,?,?,?,?,?)",
                    r.email, r.hashedOtp, r.expiresAt, r.used, r.createdAt, r.attempts);
        }
    }

    @Transactional
    public void prune() {
        long cutoff = System.currentTimeMillis() - 86_400_000L;
        jdbc.update("DELETE FROM otp_records WHERE used = TRUE OR (expires_at < ? AND created_at < ?)",
                System.currentTimeMillis(), cutoff);
    }
}
