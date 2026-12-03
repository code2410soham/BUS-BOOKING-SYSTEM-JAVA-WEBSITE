package com.aeroline.service.storage;

import com.aeroline.util.PathResolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.file.Files;
import java.util.Optional;

/**
 * Local filesystem adapter for development.
 */
@Service
@ConditionalOnProperty(name = "aeroline.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalTicketStorageService implements TicketStorageService {

    private final File rootDir;

    public LocalTicketStorageService(@Value("${aeroline.tickets-dir:../tickets}") String ticketsDir) {
        String resolved = PathResolver.resolveTicketsDir(ticketsDir);
        this.rootDir = new File(resolved);
        this.rootDir.mkdirs();
    }

    @Override
    public String providerName() {
        return "LOCAL";
    }

    @Override
    public void putObject(String objectKey, byte[] content, String contentType) {
        try {
            File target = resolveSafe(objectKey);
            if (target.getParentFile() != null) target.getParentFile().mkdirs();
            Files.write(target.toPath(), content);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to write local ticket artifact: " + objectKey, e);
        }
    }

    @Override
    public Optional<byte[]> getObject(String objectKey) {
        try {
            File target = resolveSafe(objectKey);
            if (!target.exists()) return Optional.empty();
            return Optional.of(Files.readAllBytes(target.toPath()));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    @Override
    public boolean exists(String objectKey) {
        return resolveSafe(objectKey).exists();
    }

    @Override
    public boolean deleteObject(String objectKey) {
        try {
            File target = resolveSafe(objectKey);
            return target.exists() && target.delete();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public Optional<String> generatePresignedGetUrl(String objectKey, int expirySeconds) {
        return Optional.empty();
    }

    private File resolveSafe(String objectKey) {
        String clean = objectKey.replace("\\", "/").replaceAll("^/+", "");
        // Keep flat compatibility in local tickets/ directory
        if (clean.startsWith("tickets/")) {
            clean = clean.substring("tickets/".length());
        }
        File f = new File(rootDir, clean);
        if (!f.toPath().normalize().startsWith(rootDir.toPath().normalize())) {
            throw new SecurityException("Invalid object key path");
        }
        return f;
    }
}
