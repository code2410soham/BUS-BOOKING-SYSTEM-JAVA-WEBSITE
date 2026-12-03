package com.aeroline.service;

import com.aeroline.model.AuditLog;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * AuditService — persists timestamped user activity & security audit logs
 * in data/audit_logs.txt.
 */
@Service
public class AuditService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final File file;

    public AuditService(@Value("${aeroline.data-dir:../data}") String dataDir) {
        new File(dataDir).mkdirs();
        this.file = new File(dataDir, "audit_logs.txt");
    }

    public synchronized void log(String username, String role, String action, String details) {
        String ts = LocalDateTime.now().format(FMT);
        String cleanDetails = details == null ? "" : details.replace("|", "/").replace("\n", " ").replace("\r", "");
        try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(file, true), StandardCharsets.UTF_8))) {
            pw.println(ts + "|" + safe(username) + "|" + safe(role) + "|" + safe(action) + "|" + cleanDetails);
        } catch (IOException ignored) {}
    }

    public synchronized List<AuditLog> getRecentLogs(int limit) {
        List<AuditLog> all = new ArrayList<>();
        if (!file.exists()) return all;
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] p = line.split("\\|", -1);
                if (p.length < 5) continue;
                all.add(new AuditLog(p[0], p[1], p[2], p[3], p[4]));
            }
        } catch (IOException ignored) {}
        Collections.reverse(all);
        if (limit > 0 && all.size() > limit) {
            return new ArrayList<>(all.subList(0, limit));
        }
        return all;
    }

    private String safe(String s) {
        return s == null ? "" : s.replace("|", "/");
    }
}
