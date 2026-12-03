package com.aeroline.datastore;

import com.aeroline.model.OtpRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Flat-file store for OTP records.
 * Format (pipe-delimited): email|hashedOtp|expiresAt|used|createdAt|attempts
 */
@Component
public class OtpStore {

    private final File file;

    public OtpStore(@Value("${aeroline.data-dir:../data}") String dataDir) {
        new File(dataDir).mkdirs();
        this.file = new File(dataDir, "otp_records.txt");
    }

    public synchronized List<OtpRecord> load() {
        List<OtpRecord> list = new ArrayList<>();
        if (!file.exists()) return list;
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] p = line.split("\\|", -1);
                if (p.length < 5) continue;
                int attempts = p.length > 5 ? (int) parseLong(p[5]) : 0;
                OtpRecord r = new OtpRecord(
                        p[0],
                        p[1],
                        parseLong(p[2]),
                        "true".equalsIgnoreCase(p[3]),
                        parseLong(p[4]),
                        attempts
                );
                list.add(r);
            }
        } catch (IOException ignored) {}
        return list;
    }

    public synchronized void save(List<OtpRecord> records) {
        try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(file, false), StandardCharsets.UTF_8))) {
            for (OtpRecord r : records) {
                pw.println(r.email + "|" + r.hashedOtp + "|" + r.expiresAt
                        + "|" + r.used + "|" + r.createdAt + "|" + r.attempts);
            }
        } catch (IOException ignored) {}
    }

    public synchronized void prune() {
        long cutoff = System.currentTimeMillis() - 86_400_000L;
        List<OtpRecord> all = load();
        all.removeIf(r -> r.used || (r.isExpired() && r.createdAt < cutoff));
        save(all);
    }

    private long parseLong(String s) {
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return 0L; }
    }
}
