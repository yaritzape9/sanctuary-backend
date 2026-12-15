package com.sanctuary.sanctuary_backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

/**
 * Turns a user ID into a keyed fingerprint (HMAC-SHA256, 64 hex characters) before it is
 * stored on a sighting. The same user always gets the same fingerprint, so "one confirm per
 * person" and the delete-ownership check still work, but the database alone can't name who
 * reported or confirmed. Roadmap 3.2.
 */
@Component
public class ReporterHasher {

    private static final String ALGORITHM = "HmacSHA256";
    private static final int MIN_SECRET_LENGTH = 32;

    private final SecretKeySpec key;

    public ReporterHasher(@Value("${sanctuary.reporter-hash-secret:}") String secret) {
        if (secret == null || secret.isBlank() || secret.length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException(
                "REPORTER_HASH_SECRET must be set (at least " + MIN_SECRET_LENGTH + " characters)");
        }
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    public String hash(String userId) {
        try {
            // Mac isn't thread-safe, so each call gets its own
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(userId.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            // HmacSHA256 ships with every JVM; this can't happen with a valid key
            throw new IllegalStateException("HMAC unavailable", e);
        }
    }
}
