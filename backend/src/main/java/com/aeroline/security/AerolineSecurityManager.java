package com.aeroline.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Arrays;

/**
 * SecurityManager – preserved exactly from original SecurityManager.java.
 * PBKDF2WithHmacSHA256 + legacy djb2 migration.
 */
public class AerolineSecurityManager {

    public static final int  MAX_FAILED_ATTEMPTS   = 5;
    public static final long LOCKOUT_DURATION_MS   = 2L * 60L * 1000L; // 2 minutes

    private static final String  HASH_ALGORITHM  = "PBKDF2WithHmacSHA256";
    private static final int     ITERATIONS      = 310_000;
    private static final int     KEY_LENGTH_BITS = 256;
    private static final int     SALT_BYTES      = 16;
    private static final String  PREFIX          = "PBKDF2:";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public static String hashPassword(String password) {
        try {
            byte[] salt = new byte[SALT_BYTES];
            SECURE_RANDOM.nextBytes(salt);
            byte[] hash = pbkdf2(password.toCharArray(), salt);
            return PREFIX + bytesToHex(salt) + ":" + bytesToHex(hash);
        } catch (Exception e) {
            return legacyHash(password);
        }
    }

    public static boolean verifyPassword(String rawPassword, String storedHash) {
        if (storedHash == null || storedHash.isEmpty()) return false;
        if (storedHash.startsWith(PREFIX)) {
            return verifyPbkdf2(rawPassword, storedHash);
        } else {
            return legacyHash(rawPassword).equals(storedHash);
        }
    }

    public static boolean isLegacyHash(String storedHash) {
        return storedHash != null && !storedHash.startsWith(PREFIX);
    }

    public static boolean checkAccountLocked(long lockoutUntil) {
        return lockoutUntil > 0 && System.currentTimeMillis() < lockoutUntil;
    }

    public static long getLockoutRemainingSeconds(long lockoutUntil) {
        long remaining = lockoutUntil - System.currentTimeMillis();
        return remaining > 0 ? remaining / 1000L : 0L;
    }

    public static long computeLockoutUntil() {
        return System.currentTimeMillis() + LOCKOUT_DURATION_MS;
    }

    public static String generateSessionToken() {
        byte[] bytes = new byte[16];
        SECURE_RANDOM.nextBytes(bytes);
        return bytesToHex(bytes);
    }

    private static boolean verifyPbkdf2(String rawPassword, String storedHash) {
        try {
            String[] parts = storedHash.split(":");
            if (parts.length != 3) return false;
            byte[] salt       = hexToBytes(parts[1]);
            byte[] storedKey  = hexToBytes(parts[2]);
            byte[] attemptKey = pbkdf2(rawPassword.toCharArray(), salt);
            return Arrays.equals(storedKey, attemptKey);
        } catch (Exception e) {
            return false;
        }
    }

    private static byte[] pbkdf2(char[] password, byte[] salt)
            throws NoSuchAlgorithmException, InvalidKeySpecException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, KEY_LENGTH_BITS);
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance(HASH_ALGORITHM);
            return skf.generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    public static String legacyHash(String password) {
        long hash = 5381L;
        for (int i = 0; i < password.length(); i++) {
            hash = (((hash << 5) + hash) + (int) password.charAt(i)) & 0xFFFFFFFFL;
        }
        return Long.toHexString(hash);
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b & 0xFF));
        }
        return sb.toString();
    }

    private static byte[] hexToBytes(String hex) {
        int len = hex.length();
        byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(hex.charAt(i), 16) << 4)
                                 + Character.digit(hex.charAt(i + 1), 16));
        }
        return data;
    }
}
