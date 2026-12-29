package com.dentistry.identity.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One refresh token. We keep only its hash, never the token itself. */
@Entity
@Table(name = "refresh_token")
class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    /** The same for all tokens that came from one login. */
    @Column(name = "family_id")
    private UUID loginId;
    private String tokenHash;
    private Instant expiresAt;
    /** When a newer token took its place. Empty = this is the current one. */
    private Instant replacedAt;

    protected RefreshToken() {} // for JPA

    RefreshToken(long userId, UUID loginId, String tokenHash, Instant expiresAt) {
        this.userId = userId;
        this.loginId = loginId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    boolean isExpiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    boolean wasReplacedBefore(Instant moment) {
        return replacedAt != null && replacedAt.isBefore(moment);
    }

    void markReplaced(Instant now) {
        if (replacedAt == null) replacedAt = now;
    }

    UUID getLoginId() { return loginId; }
    Instant getExpiresAt() { return expiresAt; }
}
