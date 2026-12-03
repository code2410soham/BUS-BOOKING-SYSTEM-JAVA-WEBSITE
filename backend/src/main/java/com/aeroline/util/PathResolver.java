package com.aeroline.util;

import java.io.File;

/**
 * PathResolver – Resolves dynamic file paths for data and tickets directories
 * across both parent workspace and backend working directories.
 */
public class PathResolver {

    public static String resolveDataDir(String configured) {
        if (configured != null && !configured.isBlank()) {
            File cfg = new File(configured);
            if (cfg.isAbsolute()) {
                cfg.mkdirs();
                return cfg.getAbsolutePath();
            }
            if (new File(cfg, "users.txt").exists() || new File(cfg, "buses.txt").exists()) {
                return cfg.getAbsolutePath();
            }
        }
        File cwdData = new File("data");
        if (new File(cwdData, "users.txt").exists() || new File(cwdData, "buses.txt").exists()) {
            return cwdData.getAbsolutePath();
        }
        File parentData = new File("../data");
        if (new File(parentData, "users.txt").exists() || new File(parentData, "buses.txt").exists()) {
            return parentData.getAbsolutePath();
        }
        if (configured != null && !configured.isBlank()) {
            File cfg = new File(configured);
            if (cfg.exists()) {
                return cfg.getAbsolutePath();
            }
        }
        if (cwdData.exists()) {
            return cwdData.getAbsolutePath();
        }
        if (parentData.exists()) {
            return parentData.getAbsolutePath();
        }
        cwdData.mkdirs();
        return cwdData.getAbsolutePath();
    }

    public static String resolveTicketsDir(String configured) {
        if (configured != null && !configured.isBlank()) {
            File cfg = new File(configured);
            if (cfg.isAbsolute()) {
                cfg.mkdirs();
                return cfg.getAbsolutePath();
            }
            if (cfg.exists()) {
                return cfg.getAbsolutePath();
            }
        }
        File cwdTickets = new File("tickets");
        if (cwdTickets.exists()) {
            return cwdTickets.getAbsolutePath();
        }
        File parentTickets = new File("../tickets");
        if (parentTickets.exists()) {
            return parentTickets.getAbsolutePath();
        }
        cwdTickets.mkdirs();
        return cwdTickets.getAbsolutePath();
    }
}
