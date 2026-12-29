package com.dentistry.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/**
 * Decision 3: one shared secret from JWT_SECRET, and the app refuses to start with a bad one.
 * JwtSecret.of(...) is called while the app starts, so throwing here stops the startup.
 */
class JwtSecretTest {

    @Test
    void missingSecretIsRefused() {
        assertThatThrownBy(() -> JwtSecret.of(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
        assertThatThrownBy(() -> JwtSecret.of("   "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    /** HS256 needs a key of at least 256 bits = 32 bytes; shorter keys are easier to guess. */
    @Test
    void secretShorterThan32BytesIsRefused() {
        assertThatThrownBy(() -> JwtSecret.of("a".repeat(31)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32");
    }

    /** Same idea as the admin password: the value copied from .env.example is publicly known. */
    @Test
    void examplePlaceholderIsRefused() {
        assertThatThrownBy(() -> JwtSecret.of("change-me-to-a-long-random-secret-value"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void goodSecretBecomesAnHmacSha256Key() {
        var secret = JwtSecret.of("a".repeat(32));
        assertThat(secret.key().getAlgorithm()).isEqualTo("HmacSHA256");
        assertThat(secret.key().getEncoded()).hasSize(32);
    }
}
