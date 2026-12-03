package com.aeroline.service.storage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

/**
 * Supabase private object storage adapter using Supabase Storage REST APIs.
 * Active when aeroline.storage.type=supabase.
 * Never exposes the service-role key to frontend code.
 */
@Service
@ConditionalOnProperty(name = "aeroline.storage.type", havingValue = "supabase")
public class SupabaseTicketStorageService implements TicketStorageService {

    private static final Logger log = LoggerFactory.getLogger(SupabaseTicketStorageService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String supabaseUrl;
    private final String serviceRoleKey;
    private final String bucket;
    private final int maxRetries;
    private final HttpClient httpClient;
    private volatile boolean bucketVerified = false;

    @Autowired
    public SupabaseTicketStorageService(
            @Value("${aeroline.supabase.url:}") String supabaseUrl,
            @Value("${aeroline.supabase.service-role-key:}") String serviceRoleKey,
            @Value("${aeroline.supabase.bucket:aeroline-tickets}") String bucket,
            @Value("${aeroline.supabase.max-retries:3}") int maxRetries) {
        this(supabaseUrl, serviceRoleKey, bucket, maxRetries,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    public SupabaseTicketStorageService(
            String supabaseUrl,
            String serviceRoleKey,
            String bucket,
            int maxRetries,
            HttpClient httpClient) {
        if (supabaseUrl == null || supabaseUrl.isBlank()
                || serviceRoleKey == null || serviceRoleKey.isBlank()) {
            throw new IllegalStateException(
                    "SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY must be configured when aeroline.storage.type=supabase");
        }
        String base = supabaseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        this.supabaseUrl = base;
        this.serviceRoleKey = serviceRoleKey.trim();
        this.bucket = (bucket == null || bucket.isBlank()) ? "aeroline-tickets" : bucket.trim();
        this.maxRetries = Math.max(1, maxRetries);
        this.httpClient = httpClient;
    }

    @Override
    public String providerName() {
        return "SUPABASE";
    }

    @Override
    public void putObject(String objectKey, byte[] content, String contentType) {
        String cleanKey = sanitizeKey(objectKey);
        if (content == null) {
            throw new IllegalArgumentException("Ticket content must not be null for key: " + cleanKey);
        }
        ensurePrivateBucket();

        String uri = supabaseUrl + "/storage/v1/object/" + encodeSegment(bucket) + "/" + encodePath(cleanKey);
        String resolvedContentType = (contentType == null || contentType.isBlank())
                ? "application/octet-stream"
                : contentType;

        Exception lastError = null;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                HttpRequest req = baseRequest(uri)
                        .timeout(Duration.ofSeconds(25))
                        .header("Content-Type", resolvedContentType)
                        .header("x-upsert", "true")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(content))
                        .build();

                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                int status = resp.statusCode();
                if (status >= 200 && status < 300) {
                    return;
                }
                if (status == 404 && !bucketVerified) {
                    ensurePrivateBucket();
                }
                if (isRetryableStatus(status) && attempt < maxRetries) {
                    log.warn("Supabase upload transient status {} for {} (attempt {}/{})",
                            status, cleanKey, attempt, maxRetries);
                    sleepBackoff(attempt);
                    continue;
                }
                throw new IllegalStateException("Supabase upload failed with HTTP " + status
                        + " for key " + cleanKey + ": " + safeBody(resp.body()));
            } catch (IOException e) {
                lastError = e;
                if (attempt < maxRetries) {
                    log.warn("Supabase upload I/O error for {} (attempt {}/{}): {}",
                            cleanKey, attempt, maxRetries, e.getMessage());
                    sleepBackoff(attempt);
                    continue;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while uploading ticket artifact: " + cleanKey, e);
            }
        }
        throw new IllegalStateException("Failed to upload ticket artifact to Supabase Storage after "
                + maxRetries + " attempts: " + cleanKey, lastError);
    }

    @Override
    public Optional<byte[]> getObject(String objectKey) {
        String cleanKey = sanitizeKey(objectKey);
        String uri = supabaseUrl + "/storage/v1/object/" + encodeSegment(bucket) + "/" + encodePath(cleanKey);

        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                HttpRequest req = baseRequest(uri)
                        .timeout(Duration.ofSeconds(25))
                        .GET()
                        .build();

                HttpResponse<byte[]> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofByteArray());
                int status = resp.statusCode();
                if (status >= 200 && status < 300) {
                    return Optional.ofNullable(resp.body());
                }
                if (status == 404) {
                    return Optional.empty();
                }
                if (status == 400 && resp.body() != null) {
                    String err = new String(resp.body(), StandardCharsets.UTF_8).toLowerCase();
                    if (err.contains("not_found") || err.contains("not found")) {
                        return Optional.empty();
                    }
                }
                if (isRetryableStatus(status) && attempt < maxRetries) {
                    log.warn("Supabase download transient status {} for {} (attempt {}/{})",
                            status, cleanKey, attempt, maxRetries);
                    sleepBackoff(attempt);
                    continue;
                }
                log.warn("Supabase download failed with HTTP {} for {}", status, cleanKey);
                return Optional.empty();
            } catch (IOException e) {
                if (attempt < maxRetries) {
                    log.warn("Supabase download I/O error for {} (attempt {}/{}): {}",
                            cleanKey, attempt, maxRetries, e.getMessage());
                    sleepBackoff(attempt);
                    continue;
                }
                log.warn("Supabase download failed after {} attempts for {}: {}", maxRetries, cleanKey, e.getMessage());
                return Optional.empty();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    @Override
    public boolean exists(String objectKey) {
        String cleanKey = sanitizeKey(objectKey);
        String uri = supabaseUrl + "/storage/v1/object/" + encodeSegment(bucket) + "/" + encodePath(cleanKey);
        try {
            HttpRequest req = baseRequest(uri)
                    .timeout(Duration.ofSeconds(10))
                    .method("HEAD", HttpRequest.BodyPublishers.noBody())
                    .build();
            HttpResponse<Void> resp = httpClient.send(req, HttpResponse.BodyHandlers.discarding());
            return resp.statusCode() >= 200 && resp.statusCode() < 300;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean deleteObject(String objectKey) {
        String cleanKey = sanitizeKey(objectKey);
        String uri = supabaseUrl + "/storage/v1/object/" + encodeSegment(bucket) + "/" + encodePath(cleanKey);

        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                HttpRequest req = baseRequest(uri)
                        .timeout(Duration.ofSeconds(15))
                        .DELETE()
                        .build();
                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                int status = resp.statusCode();
                if (status >= 200 && status < 300) {
                    return true;
                }
                if (status == 404) {
                    return false;
                }
                if (isRetryableStatus(status) && attempt < maxRetries) {
                    log.warn("Supabase delete transient status {} for {} (attempt {}/{})",
                            status, cleanKey, attempt, maxRetries);
                    sleepBackoff(attempt);
                    continue;
                }
                log.warn("Supabase delete failed with HTTP {} for {}: {}", status, cleanKey, safeBody(resp.body()));
                return false;
            } catch (IOException e) {
                if (attempt < maxRetries) {
                    sleepBackoff(attempt);
                    continue;
                }
                log.warn("Supabase delete failed after {} attempts for {}: {}", maxRetries, cleanKey, e.getMessage());
                return false;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    @Override
    public Optional<String> generatePresignedGetUrl(String objectKey, int expirySeconds) {
        String cleanKey = sanitizeKey(objectKey);
        String uri = supabaseUrl + "/storage/v1/object/sign/" + encodeSegment(bucket) + "/" + encodePath(cleanKey);
        try {
            String body = "{\"expiresIn\":" + Math.max(30, expirySeconds) + "}";
            HttpRequest req = baseRequest(uri)
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() >= 200 && resp.statusCode() < 300 && resp.body() != null) {
                JsonNode node = MAPPER.readTree(resp.body());
                String signed = node.path("signedURL").asText("");
                if (!signed.isBlank()) {
                    if (signed.startsWith("http://") || signed.startsWith("https://")) {
                        return Optional.of(signed);
                    }
                    String path = signed.startsWith("/") ? signed : "/" + signed;
                    if (!path.startsWith("/storage/v1")) {
                        path = "/storage/v1" + path;
                    }
                    return Optional.of(supabaseUrl + path);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Could not create Supabase signed URL for {}: {}", cleanKey, e.getMessage());
        }
        return Optional.empty();
    }

    public synchronized void ensurePrivateBucket() {
        if (bucketVerified) return;
        String checkUri = supabaseUrl + "/storage/v1/bucket/" + encodeSegment(bucket);
        try {
            HttpRequest checkReq = baseRequest(checkUri)
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();
            HttpResponse<String> checkResp = httpClient.send(checkReq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (checkResp.statusCode() >= 200 && checkResp.statusCode() < 300) {
                bucketVerified = true;
                return;
            }
            if (checkResp.statusCode() == 404 || checkResp.statusCode() == 400) {
                String createUri = supabaseUrl + "/storage/v1/bucket";
                String payload = MAPPER.writeValueAsString(java.util.Map.of(
                        "id", bucket,
                        "name", bucket,
                        "public", false
                ));
                HttpRequest createReq = baseRequest(createUri)
                        .timeout(Duration.ofSeconds(10))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> createResp = httpClient.send(createReq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (createResp.statusCode() >= 200 && createResp.statusCode() < 300 || createResp.statusCode() == 409) {
                    log.info("Ensured private Supabase Storage bucket '{}'", bucket);
                    bucketVerified = true;
                } else {
                    log.warn("Supabase bucket creation returned HTTP {}: {}", createResp.statusCode(), safeBody(createResp.body()));
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Could not verify/create Supabase bucket '{}': {}", bucket, e.getMessage());
        }
    }

    private HttpRequest.Builder baseRequest(String uri) {
        return HttpRequest.newBuilder()
                .uri(URI.create(uri))
                .header("Authorization", "Bearer " + serviceRoleKey)
                .header("apikey", serviceRoleKey);
    }

    private static boolean isRetryableStatus(int status) {
        return status == 408 || status == 429 || status >= 500;
    }

    private static void sleepBackoff(int attempt) {
        try {
            Thread.sleep(200L * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String sanitizeKey(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            throw new IllegalArgumentException("Object key must not be blank");
        }
        String clean = objectKey.replace("\\", "/").replaceAll("^/+", "");
        if (clean.contains("..")) {
            throw new SecurityException("Invalid object key path");
        }
        return clean;
    }

    private static String encodePath(String path) {
        String[] parts = path.split("/");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append('/');
            sb.append(encodeSegment(parts[i]));
        }
        return sb.toString();
    }

    private static String encodeSegment(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String safeBody(String body) {
        if (body == null) return "";
        return body.length() > 300 ? body.substring(0, 300) + "..." : body;
    }
}
