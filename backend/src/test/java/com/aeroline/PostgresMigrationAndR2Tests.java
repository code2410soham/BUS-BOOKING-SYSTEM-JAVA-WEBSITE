package com.aeroline;

import com.aeroline.datastore.DataStore;
import com.aeroline.model.*;
import com.aeroline.security.JwtTokenProvider;
import com.aeroline.service.*;
import com.aeroline.service.storage.SupabaseTicketStorageService;
import com.aeroline.service.storage.TicketStorageService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.File;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class PostgresMigrationAndR2Tests {

    @TempDir
    static Path tempDir;

    @DynamicPropertySource
    static void overrideProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:pg_mig_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        registry.add("aeroline.data-dir", () -> tempDir.resolve("data").toAbsolutePath().toString());
        registry.add("aeroline.tickets-dir", () -> tempDir.resolve("tickets").toAbsolutePath().toString());
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataStore dataStore;

    @Autowired
    private FlatFileImporterService importerService;

    @Autowired
    private TicketStorageService storageService;

    @Autowired
    private TicketService ticketService;

    @Autowired
    private WhatsAppService whatsAppService;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void idempotentImporterPersistsFlatFilesAndTicketsWithoutDuplicates() throws Exception {
        Path dataPath = tempDir.resolve("data");
        Path ticketsPath = tempDir.resolve("tickets");
        Files.createDirectories(dataPath);
        Files.createDirectories(ticketsPath);

        // Create sample flat files including 1 malformed row
        Files.writeString(dataPath.resolve("users.txt"),
                "imp_user|hash123|Imported User|+919000012345|imp@example.com|CUSTOMER|0|0|2026-01-01 10:00:00||true|Pune\n"
                + "MALFORMED_USER_ROW\n",
                StandardCharsets.UTF_8);
        Files.writeString(dataPath.resolve("buses.txt"),
                "BUS-IMP1|Import Express|AC Seater|Pune|Mumbai|08:00 AM|12:00 PM|450.0|40|ACTIVE||Lonavala|DAILY\n",
                StandardCharsets.UTF_8);
        Files.writeString(dataPath.resolve("bookings.txt"),
                "TXN-IMP1|PNR-IMP001|imp_user|BUS-IMP1|2026-12-25|1,2|Imported User:25:M|945.0|SUCCESSFUL|PAY-IMP1|BOOKED|2026-12-01 10:00:00\n",
                StandardCharsets.UTF_8);
        Files.writeString(dataPath.resolve("payments.txt"),
                "PAY-IMP1|TXN-IMP1|imp_user|945.0|UPI|SUCCESSFUL|2026-12-01 10:00:00|Imported payment\n",
                StandardCharsets.UTF_8);
        Files.writeString(ticketsPath.resolve("ticket_TXN-IMP1.html"), "<html>Ticket</html>", StandardCharsets.UTF_8);

        // 1. Dry-run must NOT write to DB
        FlatFileImporterService.MigrationReport dry = importerService.importAll(true);
        assertTrue(dry.dryRun());
        assertEquals(1, dry.malformedLines().size());
        assertEquals(1, dry.insertedCounts().get("bookings.txt"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM bookings WHERE booking_id = 'TXN-IMP1'", Integer.class));

        // 2. Actual import creates backup, inserts records, migrates ticket artifact
        FlatFileImporterService.MigrationReport live = importerService.importAll(false);
        assertFalse(live.dryRun());
        assertTrue(live.valid());
        assertTrue(new File(live.backupPath()).exists(), "Backup directory must be created");
        assertEquals(1, live.ticketsMigrated());
        assertTrue(storageService.exists("tickets/ticket_TXN-IMP1.html"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM ticket_artifacts WHERE booking_id = 'TXN-IMP1' AND pnr = 'PNR-IMP001' AND owner_username = 'imp_user'", Integer.class));

        // Original flat files must remain untouched
        assertTrue(Files.exists(dataPath.resolve("bookings.txt")));
        assertTrue(Files.exists(ticketsPath.resolve("ticket_TXN-IMP1.html")));

        // 3. Repeated run must be 100% idempotent (0 new inserts, 1 skipped duplicate)
        FlatFileImporterService.MigrationReport repeat = importerService.importAll(false);
        assertEquals(0, repeat.insertedCounts().get("bookings.txt"));
        assertEquals(1, repeat.skippedDuplicates().get("bookings.txt"));
        assertEquals(0, repeat.ticketsMigrated());
    }

    @Test
    void whatsappQueueAndResetTokenPersistInDatabase() {
        // Ensure a bus + booking exist
        Bus bus = new Bus("BUS-WA1", "WA Express", "AC", "A", "B", "08:00 AM", "12:00 PM", 100.0, 20);
        List<Bus> buses = dataStore.loadBuses();
        buses.add(bus);
        dataStore.saveBuses(buses);

        Booking bk = new Booking("TXN-WA1", "PNR-WA001", "soham", "BUS-WA1", "2026-12-28",
                List.of(1), List.of(new Passenger("Test", 25, 'M')), 105.0, "SUCCESSFUL", "PAY-WA1", "BOOKED", "2026-12-03 12:00:00");
        List<Booking> bookings = dataStore.loadBookings();
        bookings.add(bk);
        dataStore.saveBookings(bookings);

        // Queue WhatsApp task -> persisted in DB & polled via SQL
        WhatsAppDelivery d = whatsAppService.queueDelivery("TXN-WA1", "+919999999999", "Test WA Body", false);
        var polled = whatsAppService.pollTask();
        assertTrue(polled.isPresent());
        assertEquals(d.deliveryId, polled.get().deliveryId());
        assertEquals("Test WA Body", polled.get().message());

        // Single-use reset token persisted in used_reset_tokens table
        String token = jwtTokenProvider.generateResetToken("persist@example.com");
        assertEquals("persist@example.com", jwtTokenProvider.consumeResetToken(token));
        assertThrows(Exception.class, () -> jwtTokenProvider.consumeResetToken(token));
    }

    @Test
    void supabaseStorageHandlesPrivateBucketRetriesAndMissingFiles() throws Exception {
        Map<String, byte[]> store = new ConcurrentHashMap<>();
        AtomicBoolean bucketCreated = new AtomicBoolean(false);
        AtomicBoolean bucketPrivate = new AtomicBoolean(false);
        AtomicInteger uploadAttempts = new AtomicInteger(0);

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/storage/v1/", ex -> {
            String path = ex.getRequestURI().getPath();
            String method = ex.getRequestMethod();
            String auth = ex.getRequestHeaders().getFirst("Authorization");
            String apiKey = ex.getRequestHeaders().getFirst("apikey");

            if (!"Bearer test-service-key".equals(auth) || !"test-service-key".equals(apiKey)) {
                ex.sendResponseHeaders(401, -1);
                ex.close();
                return;
            }

            if (path.equals("/storage/v1/bucket/aeroline-tickets") && "GET".equals(method)) {
                ex.sendResponseHeaders(bucketCreated.get() ? 200 : 404, -1);
                ex.close();
                return;
            }
            if (path.equals("/storage/v1/bucket") && "POST".equals(method)) {
                String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                bucketCreated.set(true);
                bucketPrivate.set(body.contains("\"public\":false"));
                byte[] resp = "{\"name\":\"aeroline-tickets\"}".getBytes(StandardCharsets.UTF_8);
                ex.sendResponseHeaders(200, resp.length);
                try (OutputStream os = ex.getResponseBody()) { os.write(resp); }
                return;
            }
            if (path.startsWith("/storage/v1/object/aeroline-tickets/")) {
                String key = path.substring("/storage/v1/object/aeroline-tickets/".length());
                if ("POST".equals(method)) {
                    int attempt = uploadAttempts.incrementAndGet();
                    if (attempt == 1) {
                        ex.sendResponseHeaders(503, -1);
                        ex.close();
                        return;
                    }
                    assertEquals("true", ex.getRequestHeaders().getFirst("x-upsert"));
                    byte[] data = ex.getRequestBody().readAllBytes();
                    store.put(key, data);
                    byte[] resp = "{\"Key\":\"aeroline-tickets/ok\"}".getBytes(StandardCharsets.UTF_8);
                    ex.sendResponseHeaders(200, resp.length);
                    try (OutputStream os = ex.getResponseBody()) { os.write(resp); }
                    return;
                }
                if ("GET".equals(method)) {
                    byte[] data = store.get(key);
                    if (data == null) {
                        ex.sendResponseHeaders(404, -1);
                        ex.close();
                        return;
                    }
                    ex.sendResponseHeaders(200, data.length);
                    try (OutputStream os = ex.getResponseBody()) { os.write(data); }
                    return;
                }
                if ("HEAD".equals(method)) {
                    ex.sendResponseHeaders(store.containsKey(key) ? 200 : 404, -1);
                    ex.close();
                    return;
                }
                if ("DELETE".equals(method)) {
                    byte[] removed = store.remove(key);
                    ex.sendResponseHeaders(removed != null ? 200 : 404, -1);
                    ex.close();
                    return;
                }
            }
            ex.sendResponseHeaders(404, -1);
            ex.close();
        });
        server.start();

        try {
            String baseUrl = "http://localhost:" + server.getAddress().getPort();
            SupabaseTicketStorageService supabase = new SupabaseTicketStorageService(
                    baseUrl, "test-service-key", "aeroline-tickets", 3, HttpClient.newHttpClient());

            assertEquals("SUPABASE", supabase.providerName());
            byte[] pdfSample = "%PDF-1.4 test ticket".getBytes(StandardCharsets.UTF_8);
            supabase.putObject("tickets/ticket_TXN-SUP1.pdf", pdfSample, "application/pdf");

            assertTrue(bucketCreated.get());
            assertTrue(bucketPrivate.get(), "Bucket must be created as private");
            assertEquals(2, uploadAttempts.get(), "Should retry once after 503");
            assertTrue(supabase.exists("tickets/ticket_TXN-SUP1.pdf"));
            assertArrayEquals(pdfSample, supabase.getObject("tickets/ticket_TXN-SUP1.pdf").orElseThrow());

            // Missing file handling
            assertFalse(supabase.exists("tickets/missing.pdf"));
            assertTrue(supabase.getObject("tickets/missing.pdf").isEmpty());

            // Delete object handling
            assertTrue(supabase.deleteObject("tickets/ticket_TXN-SUP1.pdf"));
            assertFalse(supabase.exists("tickets/ticket_TXN-SUP1.pdf"));
            assertFalse(supabase.deleteObject("tickets/ticket_TXN-SUP1.pdf"));
        } finally {
            server.stop(0);
        }
    }
}
