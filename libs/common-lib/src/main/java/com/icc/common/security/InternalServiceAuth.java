package com.icc.common.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Derives and verifies a deterministic internal service key from JWT_SECRET
 * so scheduled jobs / webhooks in one microservice can call /internal/** endpoints
 * in another without exposing /internal/** publicly.
 */
public final class InternalServiceAuth {

    public static final String HEADER = "X-ICC-Internal-Key";
    public static final String ROLE_INTERNAL_SERVICE = "ROLE_INTERNAL_SERVICE";

    private InternalServiceAuth() {
    }

    public static String deriveKey(String jwtSecret) {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            return "";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((jwtSecret + ":icc-internal-service").getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static boolean matches(String expectedKey, String providedKey) {
        if (expectedKey == null || expectedKey.isBlank() || providedKey == null || providedKey.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                expectedKey.getBytes(StandardCharsets.UTF_8),
                providedKey.getBytes(StandardCharsets.UTF_8));
    }
}
