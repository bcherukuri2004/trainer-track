package com.airexon.trainertrack.branch;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;

/**
 * Branch QR payload format: {@code TRAINERTRACK|v1|<BRANCH_CODE>|<token>}.
 * The token is a 256-bit random secret; the code is only a human-readable hint.
 */
public final class QrCodes {

    public static final String PREFIX = "TRAINERTRACK|v1|";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_PAYLOAD = 200;

    private QrCodes() {
    }

    public static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String payload(Branch b) {
        return PREFIX + b.getCode() + "|" + b.getQrToken();
    }

    /** Extracts the token from a scanned payload, or empty if it isn't a TrainerTrack code. */
    public static Optional<String> tokenFrom(String payload) {
        if (payload == null || payload.length() > MAX_PAYLOAD) {
            return Optional.empty();
        }
        String p = payload.trim();
        if (!p.startsWith(PREFIX)) {
            return Optional.empty();
        }
        String[] parts = p.substring(PREFIX.length()).split("\\|", -1);
        if (parts.length != 2 || parts[0].isEmpty() || !parts[1].matches("^[A-Za-z0-9_-]{20,64}$")) {
            return Optional.empty();
        }
        return Optional.of(parts[1]);
    }
}
