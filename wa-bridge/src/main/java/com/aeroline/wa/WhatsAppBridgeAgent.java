package com.aeroline.wa;

import java.io.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Properties;
import java.util.concurrent.*;
import java.util.logging.*;

/**
 * WhatsAppBridgeAgent – the local operator-side agent.
 *
 * Runs on the operator's Windows PC. Polls the backend for pending WhatsApp
 * delivery tasks, launches WhatsApp Desktop via the whatsapp:// protocol URI,
 * executes whatsapp_automation.ps1 (the original PowerShell script, unchanged),
 * and ACKs the result back to the backend.
 *
 * This preserves the original FREE WhatsApp Desktop automation workflow exactly.
 *
 * Usage:
 *   java -jar wa-bridge.jar
 *   (reads wa-bridge.properties from same directory)
 *
 * wa-bridge.properties:
 *   backend.url=http://localhost:8080
 *   bridge.secret=wa-bridge-local-secret-change-in-prod
 *   poll.interval.ms=3000
 *   whatsapp.script=whatsapp_automation.ps1
 */
public class WhatsAppBridgeAgent {

    private static final Logger LOG = Logger.getLogger(WhatsAppBridgeAgent.class.getName());

    private String backendUrl;
    private String bridgeSecret;
    private int    pollIntervalMs;
    private String psScriptPath;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public static void main(String[] args) throws Exception {
        // Set up console logging
        LogManager.getLogManager().reset();
        ConsoleHandler handler = new ConsoleHandler();
        handler.setFormatter(new SimpleFormatter());
        handler.setLevel(Level.ALL);
        LOG.addHandler(handler);
        LOG.setLevel(Level.INFO);

        new WhatsAppBridgeAgent().run();
    }

    public void run() throws Exception {
        loadConfig();
        LOG.info("=== Aeroline WhatsApp Bridge Agent started ===");
        LOG.info("Backend: " + backendUrl);
        LOG.info("Poll interval: " + pollIntervalMs + " ms");
        LOG.info("PS Script: " + psScriptPath);

        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleWithFixedDelay(this::pollAndDeliver,
                0, pollIntervalMs, TimeUnit.MILLISECONDS);

        // Keep running
        Thread.currentThread().join();
    }

    private void pollAndDeliver() {
        try {
            HttpRequest pollRequest = HttpRequest.newBuilder()
                    .uri(URI.create(backendUrl + "/api/whatsapp/bridge/poll"))
                    .header("X-Bridge-Secret", bridgeSecret)
                    .GET()
                    .timeout(Duration.ofSeconds(10))
                    .build();

            HttpResponse<String> response = http.send(pollRequest,
                    HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 204) {
                // No pending tasks
                return;
            }

            if (response.statusCode() != 200) {
                LOG.warning("Bridge poll returned HTTP " + response.statusCode());
                return;
            }

            String body = response.body();
            if (body == null || body.isBlank() || body.equals("null")) return;

            // Parse JSON manually (no external deps)
            String deliveryId = extractJsonField(body, "deliveryId");
            String phone      = extractJsonField(body, "phone");
            String message    = extractJsonField(body, "message");

            if (deliveryId == null || phone == null) {
                LOG.warning("Received malformed task: " + body);
                return;
            }

            LOG.info("[TASK] DeliveryId=" + deliveryId + " Phone=" + phone);

            boolean success = sendViaWhatsApp(phone, message);
            String status   = success ? "SENT" : "UNKNOWN";
            String notes    = success
                    ? "Dispatched via WhatsApp Desktop automation"
                    : "Automation completed; manual check may be needed";

            ack(deliveryId, status, notes);

        } catch (Exception e) {
            // Don't crash the scheduler
            LOG.log(Level.WARNING, "Poll/deliver error: " + e.getMessage(), e);
        }
    }

    /**
     * Launches WhatsApp Desktop via whatsapp:// URI, then runs the PowerShell
     * automation script (unchanged from original whatsapp_automation.ps1).
     */
    private boolean sendViaWhatsApp(String phone, String message) {
        try {
            // 1. Clean phone number (preserve original sanitization)
            String cleanPhone = phone.replaceAll("[^0-9+]", "");
            if (cleanPhone.startsWith("0")) {
                cleanPhone = "91" + cleanPhone.substring(1);
            } else if (!cleanPhone.startsWith("+") && !cleanPhone.startsWith("91")) {
                cleanPhone = "91" + cleanPhone;
            }
            cleanPhone = cleanPhone.replace("+", "");

            String encodedMsg = URLEncoder.encode(message, StandardCharsets.UTF_8);
            String waUrl = "whatsapp://send?phone=" + cleanPhone + "&text=" + encodedMsg;

            // 2. Launch WhatsApp Desktop (matches original Java WhatsAppService.launchProtocolUri)
            LOG.info("[WA] Launching WhatsApp Desktop for: +" + cleanPhone);
            new ProcessBuilder("cmd", "/c", "start", "", waUrl).start();

            // 3. Wait for window to open, then run original PS script
            Thread.sleep(1500);

            File script = new File(psScriptPath);
            if (!script.exists()) {
                // Fallback: try same directory as jar
                script = new File("whatsapp_automation.ps1");
            }

            if (script.exists()) {
                LOG.info("[WA] Running automation script: " + script.getAbsolutePath());
                ProcessBuilder pb = new ProcessBuilder(
                        "powershell", "-NoProfile", "-ExecutionPolicy", "Bypass",
                        "-File", script.getAbsolutePath());
                pb.inheritIO();
                Process p = pb.start();
                int exitCode = p.waitFor();
                LOG.info("[WA] Script exit code: " + exitCode);
                return exitCode == 0;
            } else {
                // Fallback: basic Robot-less keystroke via PowerShell inline
                LOG.warning("[WA] PS script not found; using inline fallback");
                String inlinePs =
                    "$ws = New-Object -ComObject WScript.Shell;" +
                    "if ($ws.AppActivate('WhatsApp')) {" +
                    "  Start-Sleep -Milliseconds 1500;" +
                    "  for ($i=0;$i -lt 4;$i++) {" +
                    "    $ws.AppActivate('WhatsApp');" +
                    "    Start-Sleep -Milliseconds 200;" +
                    "    $ws.SendKeys('~');" +
                    "    Start-Sleep -Milliseconds 1200;" +
                    "  }; exit 0 } else { exit 1 }";

                ProcessBuilder pbInline = new ProcessBuilder(
                        "powershell", "-NoProfile", "-ExecutionPolicy", "Bypass",
                        "-Command", inlinePs);
                pbInline.inheritIO();
                return pbInline.start().waitFor() == 0;
            }

        } catch (Exception e) {
            LOG.log(Level.WARNING, "[WA] Error: " + e.getMessage(), e);
            return false;
        }
    }

    private void ack(String deliveryId, String status, String notes) {
        try {
            String json = String.format(
                    "{\"deliveryId\":\"%s\",\"status\":\"%s\",\"notes\":\"%s\"}",
                    esc(deliveryId), esc(status), esc(notes));

            HttpRequest ackReq = HttpRequest.newBuilder()
                    .uri(URI.create(backendUrl + "/api/whatsapp/bridge/ack"))
                    .header("X-Bridge-Secret", bridgeSecret)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .timeout(Duration.ofSeconds(10))
                    .build();

            HttpResponse<String> resp = http.send(ackReq, HttpResponse.BodyHandlers.ofString());
            LOG.info("[ACK] " + deliveryId + " -> " + status + " (HTTP " + resp.statusCode() + ")");

        } catch (Exception e) {
            LOG.log(Level.WARNING, "[ACK] Failed: " + e.getMessage(), e);
        }
    }

    private void loadConfig() {
        Properties props = new Properties();
        File configFile = new File("wa-bridge.properties");
        if (configFile.exists()) {
            try (InputStream in = new FileInputStream(configFile)) {
                props.load(in);
            } catch (IOException e) {
                LOG.warning("Could not read wa-bridge.properties: " + e.getMessage());
            }
        }

        backendUrl     = System.getenv().getOrDefault("BACKEND_URL",
                props.getProperty("backend.url", "http://localhost:8080"));
        bridgeSecret   = System.getenv().getOrDefault("BRIDGE_SECRET",
                props.getProperty("bridge.secret", "wa-bridge-local-secret-change-in-prod"));
        pollIntervalMs = Integer.parseInt(System.getenv().getOrDefault("POLL_INTERVAL_MS",
                props.getProperty("poll.interval.ms", "3000")));
        psScriptPath   = System.getenv().getOrDefault("PS_SCRIPT",
                props.getProperty("whatsapp.script", "whatsapp_automation.ps1"));
    }

    /** Minimal JSON field extractor – avoids external dependencies. */
    private String extractJsonField(String json, String field) {
        String key = "\"" + field + "\"";
        int idx = json.indexOf(key);
        if (idx < 0) return null;
        int colon = json.indexOf(':', idx);
        if (colon < 0) return null;
        int start = json.indexOf('"', colon + 1);
        if (start < 0) return null;
        int end = json.indexOf('"', start + 1);
        if (end < 0) return null;
        return json.substring(start + 1, end);
    }

    private String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
}
