package com.aeroline.service;

import com.aeroline.service.storage.TicketStorageService;
import com.aeroline.util.PathResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Idempotent flat-file -> PostgreSQL & Object Storage (R2/Local) importer.
 *
 * Safeguards:
 *  - Never deletes or overwrites original data/ or tickets/ files.
 *  - Supports dryRun=true (validates & previews without DB/R2 writes).
 *  - Creates timestamped backup of data/ and tickets/ before live import.
 *  - Detects & reports malformed lines, duplicate PNRs, and broken references.
 *  - Safe to run repeatedly (idempotent PK/PNR checks prevent duplicates).
 */
@Service
public class FlatFileImporterService {

    private static final Logger log = LoggerFactory.getLogger(FlatFileImporterService.class);
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final JdbcTemplate jdbc;
    private final TicketStorageService storageService;
    private final String dataDir;
    private final String ticketsDir;

    public FlatFileImporterService(
            JdbcTemplate jdbc,
            TicketStorageService storageService,
            @Value("${aeroline.data-dir:../data}") String dataDir,
            @Value("${aeroline.tickets-dir:../tickets}") String ticketsDir) {
        this.jdbc = jdbc;
        this.storageService = storageService;
        this.dataDir = PathResolver.resolveDataDir(dataDir);
        this.ticketsDir = PathResolver.resolveTicketsDir(ticketsDir);
    }

    public record MigrationReport(
            boolean dryRun,
            String backupPath,
            Map<String, Integer> readCounts,
            Map<String, Integer> insertedCounts,
            Map<String, Integer> skippedDuplicates,
            List<String> malformedLines,
            List<String> validationErrors,
            int ticketsMigrated,
            boolean valid
    ) {}

    @Bean
    public CommandLineRunner cliImportRunner(
            @Value("${aeroline.import.run:false}") boolean runImport,
            @Value("${aeroline.import.dry-run:true}") boolean dryRun) {
        return args -> {
            if (!runImport) return;
            log.info("=== Running FlatFileImporterService (dryRun={}) ===", dryRun);
            MigrationReport report = importAll(dryRun);
            log.info("Migration Report: valid={}, read={}, inserted={}, skipped={}, malformed={}, errors={}, ticketsMigrated={}, backup={}",
                    report.valid(), report.readCounts(), report.insertedCounts(),
                    report.skippedDuplicates(), report.malformedLines().size(),
                    report.validationErrors().size(), report.ticketsMigrated(), report.backupPath());
        };
    }

    @Transactional
    public MigrationReport importAll(boolean dryRun) {
        Map<String, Integer> read = new LinkedHashMap<>();
        Map<String, Integer> inserted = new LinkedHashMap<>();
        Map<String, Integer> skipped = new LinkedHashMap<>();
        List<String> malformed = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        String backupPath = "";
        if (!dryRun) {
            backupPath = createBackup();
        }

        // 1. Users
        importFile("users.txt", read, inserted, skipped, malformed, p -> {
            if (p.length < 5) return false;
            String username = p[0];
            String passwordHash = p[1];
            String fullName = p[2];
            String phone = p[3];
            String email = p.length >= 10 ? p[4] : (p.length > 5 ? p[5] : "");
            String role = p.length >= 10 ? p[5] : (p.length > 4 ? p[4] : "CUSTOMER");
            int failed = p.length >= 10 ? parseInt(p[6], 0) : 0;
            long lock = p.length >= 10 ? parseLong(p[7], 0L) : 0L;
            String created = p.length >= 10 ? p[8] : "";
            String lastLogin = p.length >= 10 ? p[9] : "";
            boolean emailVerified = p.length > 10 && "true".equalsIgnoreCase(p[10]);
            String address = p.length > 11 ? p[11] : "";

            if (exists("SELECT COUNT(*) FROM users WHERE username = ?", username)) return null;
            if (!dryRun) {
                jdbc.update(
                        "INSERT INTO users (username, password_hash, full_name, phone, email, email_verified, address, role, failed_attempts, lockout_until, created_at, last_login) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                        username, passwordHash, fullName, phone, email, emailVerified, address, role, failed, lock, created, lastLogin);
            }
            return true;
        });

        // 2. Buses
        Set<String> validBuses = new HashSet<>(jdbc.queryForList("SELECT bus_id FROM buses", String.class));
        importFile("buses.txt", read, inserted, skipped, malformed, p -> {
            if (p.length < 9) return false;
            String busId = p[0];
            validBuses.add(busId);
            if (exists("SELECT COUNT(*) FROM buses WHERE bus_id = ?", busId)) return null;
            if (!dryRun) {
                jdbc.update(
                        "INSERT INTO buses (bus_id, bus_name, bus_type, source, destination, dep_time, arr_time, fare, total_seats, status, operator_id, stops, operational_days) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                        busId, p[1], p[2], p[3], p[4], p[5], p[6],
                        parseDouble(p[7], 0.0), parseInt(p[8], 40),
                        p.length > 9 ? p[9] : "ACTIVE",
                        p.length > 10 ? p[10] : "",
                        p.length > 11 ? p[11] : "",
                        p.length > 12 ? p[12] : "");
            }
            return true;
        });

        // 3. Bookings
        Set<String> seenPnrs = new HashSet<>(jdbc.queryForList("SELECT pnr FROM bookings", String.class));
        Set<String> validBookings = new HashSet<>(jdbc.queryForList("SELECT booking_id FROM bookings", String.class));
        importFile("bookings.txt", read, inserted, skipped, malformed, p -> {
            if (p.length < 12) return false;
            String bookingId = p[0];
            String pnr = p[1];
            String busId = p[3];
            if (!validBuses.contains(busId)) {
                errors.add("Booking " + bookingId + " references missing bus " + busId);
                return false;
            }
            validBookings.add(bookingId);
            if (exists("SELECT COUNT(*) FROM bookings WHERE booking_id = ?", bookingId)) return null;
            if (!seenPnrs.add(pnr)) {
                errors.add("Duplicate PNR detected: " + pnr + " (booking " + bookingId + ")");
                return null;
            }
            if (!dryRun) {
                jdbc.update(
                        "INSERT INTO bookings (booking_id, pnr, username, bus_id, journey_date, seat_numbers, passengers_data, fare_paid, payment_status, payment_ref, status, created_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                        bookingId, pnr, p[2], busId, p[4], p[5], p[6],
                        parseDouble(p[7], 0.0), p[8], p[9], p[10], p[11]);
            }
            return true;
        });

        // 4. Payments
        importFile("payments.txt", read, inserted, skipped, malformed, p -> {
            if (p.length < 8) return false;
            if (!validBookings.contains(p[1])) {
                errors.add("Payment " + p[0] + " references missing booking " + p[1]);
                return false;
            }
            if (exists("SELECT COUNT(*) FROM payments WHERE payment_ref = ?", p[0])) return null;
            if (!dryRun) {
                jdbc.update(
                        "INSERT INTO payments (payment_ref, booking_id, username, amount, method, status, created_at, notes) VALUES (?,?,?,?,?,?,?,?)",
                        p[0], p[1], p[2], parseDouble(p[3], 0.0), p[4], p[5], p[6], p[7]);
            }
            return true;
        });

        // 5. Cancellations
        importFile("cancellations.txt", read, inserted, skipped, malformed, p -> {
            if (p.length < 8) return false;
            if (!validBookings.contains(p[1])) {
                errors.add("Cancellation " + p[0] + " references missing booking " + p[1]);
                return false;
            }
            if (exists("SELECT COUNT(*) FROM cancellations WHERE cancel_ref = ?", p[0])) return null;
            if (!dryRun) {
                jdbc.update(
                        "INSERT INTO cancellations (cancel_ref, booking_id, username, original_fare, refund_amount, refund_status, created_at, reason) VALUES (?,?,?,?,?,?,?,?)",
                        p[0], p[1], p[2], parseDouble(p[3], 0.0), parseDouble(p[4], 0.0), p[5], p[6], p[7]);
            }
            return true;
        });

        // 6. Route Requests
        importFile("route_requests.txt", read, inserted, skipped, malformed, p -> {
            if (p.length < 8) return false;
            if (exists("SELECT COUNT(*) FROM route_requests WHERE request_id = ?", p[0])) return null;
            if (!dryRun) {
                jdbc.update(
                        "INSERT INTO route_requests (request_id, username, source, destination, preferred_time, notes, status, created_at, admin_reply) VALUES (?,?,?,?,?,?,?,?,?)",
                        p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p.length > 8 ? p[8] : "");
            }
            return true;
        });

        // 7. WhatsApp Deliveries
        importFile("whatsapp_deliveries.txt", read, inserted, skipped, malformed, p -> {
            if (p.length < 7) return false;
            if (!validBookings.contains(p[1])) return false;
            if (exists("SELECT COUNT(*) FROM whatsapp_deliveries WHERE delivery_id = ?", p[0])) return null;
            if (!dryRun) {
                jdbc.update(
                        "INSERT INTO whatsapp_deliveries (delivery_id, booking_id, phone, status, attempt_count, last_attempt, notes, message_body) VALUES (?,?,?,?,?,?,?,?)",
                        p[0], p[1], p[2], p[3], parseInt(p[4], 0), p[5], p[6], "");
            }
            return true;
        });

        // 8. Temporal Policy (from temporal_config.properties)
        importTemporalPolicy(dryRun);

        // 9. Ticket Artifacts (tickets/ -> TicketStorageService + ticket_artifacts)
        int ticketsMigrated = migrateTickets(dryRun, validBookings, errors);

        return new MigrationReport(
                dryRun, backupPath, read, inserted, skipped,
                malformed, errors, ticketsMigrated, errors.isEmpty());
    }

    @FunctionalInterface
    private interface RowHandler {
        // Boolean.TRUE = inserted, null = skipped duplicate, Boolean.FALSE = malformed/invalid
        Boolean handle(String[] parts);
    }

    private void importFile(String filename,
                            Map<String, Integer> read,
                            Map<String, Integer> inserted,
                            Map<String, Integer> skipped,
                            List<String> malformed,
                            RowHandler handler) {
        File f = new File(dataDir, filename);
        int rCnt = 0, iCnt = 0, sCnt = 0;
        if (f.exists()) {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                String line;
                int lineNo = 0;
                while ((line = br.readLine()) != null) {
                    lineNo++;
                    line = line.replace("\uFEFF", "").trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    rCnt++;
                    Boolean res = handler.handle(line.split("\\|", -1));
                    if (Boolean.TRUE.equals(res)) iCnt++;
                    else if (res == null) sCnt++;
                    else malformed.add(filename + ":" + lineNo + " -> " + line);
                }
            } catch (IOException e) {
                malformed.add(filename + " read error: " + e.getMessage());
            }
        }
        read.put(filename, rCnt);
        inserted.put(filename, iCnt);
        skipped.put(filename, sCnt);
    }

    private void importTemporalPolicy(boolean dryRun) {
        File cfg = new File(dataDir, "temporal_config.properties");
        if (!cfg.exists() || dryRun) return;
        if (exists("SELECT COUNT(*) FROM temporal_policy WHERE id = 1")) return;
        Properties props = new Properties();
        try (InputStream in = new FileInputStream(cfg)) {
            props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            jdbc.update(
                    "INSERT INTO temporal_policy (id, operator_start_hour, operator_start_minute, operator_end_hour, operator_end_minute, operator_allowed_days, max_advance_booking_days, booking_cutoff_minutes, cancellation_cutoff_hours, reschedule_cutoff_hours, emergency_override_24x7) VALUES (1,?,?,?,?,?,?,?,?,?,?)",
                    parseInt(props.getProperty("operator.start.hour"), 6),
                    parseInt(props.getProperty("operator.start.minute"), 0),
                    parseInt(props.getProperty("operator.end.hour"), 23),
                    parseInt(props.getProperty("operator.end.minute"), 0),
                    props.getProperty("operator.allowed.days", "MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY,SATURDAY,SUNDAY"),
                    parseInt(props.getProperty("booking.advance.max.days"), 60),
                    parseInt(props.getProperty("booking.cutoff.minutes"), 30),
                    parseInt(props.getProperty("cancellation.cutoff.hours"), 2),
                    parseInt(props.getProperty("reschedule.cutoff.hours"), 4),
                    Boolean.parseBoolean(props.getProperty("emergency.override.24x7", "false")));
        } catch (Exception ignored) {}
    }

    private int migrateTickets(boolean dryRun, Set<String> validBookings, List<String> errors) {
        File dir = new File(ticketsDir);
        if (!dir.exists() || !dir.isDirectory()) return 0;
        File[] files = dir.listFiles();
        if (files == null) return 0;

        Map<String, String[]> bookingMeta = new HashMap<>();
        if (!dryRun) {
            jdbc.query("SELECT booking_id, pnr, username FROM bookings", rs -> {
                bookingMeta.put(rs.getString("booking_id"),
                        new String[]{rs.getString("pnr"), rs.getString("username")});
            });
        }

        int count = 0;
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        for (File f : files) {
            if (!f.isFile()) continue;
            String name = f.getName();
            if (!name.startsWith("ticket_") || (!name.endsWith(".html") && !name.endsWith(".pdf"))) continue;
            String bookingId = name.substring("ticket_".length(), name.lastIndexOf('.'));
            if (!validBookings.contains(bookingId)) continue;
            String type = name.endsWith(".pdf") ? "PDF" : "HTML";
            String key = "tickets/" + name;
            String contentType = "PDF".equals(type) ? "application/pdf" : "text/html; charset=UTF-8";
            if (exists("SELECT COUNT(*) FROM ticket_artifacts WHERE booking_id = ? AND artifact_type = ?", bookingId, type)) {
                continue;
            }
            if (!dryRun) {
                try {
                    byte[] bytes = Files.readAllBytes(f.toPath());
                    storageService.putObject(key, bytes, contentType);
                    String[] meta = bookingMeta.getOrDefault(bookingId, new String[]{"", ""});
                    String pnr = meta[0] != null ? meta[0] : "";
                    String owner = meta[1] != null ? meta[1] : "";
                    jdbc.update(
                            "INSERT INTO ticket_artifacts (booking_id, pnr, owner_username, artifact_type, storage_provider, object_key, content_type, size_bytes, sha256_checksum, created_at) VALUES (?,?,?,?,?,?,?,?,?,?)",
                            bookingId, pnr, owner, type, storageService.providerName(), key, contentType, bytes.length,
                            TicketService.sha256Hex(bytes), now);
                } catch (Exception e) {
                    log.error("Failed to migrate ticket artifact {}: {}", name, e.getMessage());
                    errors.add("Ticket upload failed for " + name + ": " + e.getMessage());
                    continue;
                }
            }
            count++;
        }
        return count;
    }

    private String createBackup() {
        String ts = LocalDateTime.now().format(TS_FMT);
        File backupRoot = new File(new File(dataDir, "backups"), "pre_pg_import_" + ts);
        File dataBk = new File(backupRoot, "data");
        File ticketsBk = new File(backupRoot, "tickets");
        dataBk.mkdirs();
        ticketsBk.mkdirs();
        copyDirFiles(new File(dataDir), dataBk);
        copyDirFiles(new File(ticketsDir), ticketsBk);
        return backupRoot.getAbsolutePath();
    }

    private void copyDirFiles(File srcDir, File destDir) {
        File[] files = srcDir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isFile()) {
                try {
                    Files.copy(f.toPath(), new File(destDir, f.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {}
            }
        }
    }

    private boolean exists(String sql, Object... args) {
        Integer cnt = jdbc.queryForObject(sql, Integer.class, args);
        return cnt != null && cnt > 0;
    }

    private int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private long parseLong(String s, long def) {
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return def; }
    }

    private double parseDouble(String s, double def) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return def; }
    }
}
