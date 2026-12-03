package com.aeroline.service.storage;

import java.util.Optional;

/**
 * Storage abstraction for HTML and PDF e-ticket artifacts.
 * Implementations: LocalTicketStorageService (dev) and SupabaseTicketStorageService (Supabase Storage prod).
 */
public interface TicketStorageService {

    String providerName();

    void putObject(String objectKey, byte[] content, String contentType);

    Optional<byte[]> getObject(String objectKey);

    boolean exists(String objectKey);

    boolean deleteObject(String objectKey);

    Optional<String> generatePresignedGetUrl(String objectKey, int expirySeconds);
}
