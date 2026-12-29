package com.dentistry.identity.internal;

import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/** The shared secret that signs and checks every access token. */
final class JwtSecret {

    static final int MIN_BYTES = 32;

    private final SecretKey key;

    private JwtSecret(SecretKey key) {
        this.key = key;
    }

    static JwtSecret of(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException(
                    "JWT_SECRET is not set. Put a long random value in deploy/.env.");
        }
        if (raw.startsWith("change-me")) {
            throw new IllegalStateException(
                    "JWT_SECRET is still the example value from .env.example. Set your own random value.");
        }
        byte[] bytes = raw.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET must be at least " + MIN_BYTES + " bytes long, but it is " + bytes.length + ".");
        }
        return new JwtSecret(new SecretKeySpec(bytes, "HmacSHA256"));
    }

    SecretKey key() {
        return key;
    }
}
