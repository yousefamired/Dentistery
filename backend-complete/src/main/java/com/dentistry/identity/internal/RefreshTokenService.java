package com.dentistry.identity.internal;

import com.dentistry.shared.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The refresh token: a long random text that is good for one thing, getting the next access token (decision 0007).
 *
 * <p>Every use gives a new one and retires the old one. So if a retired token shows up again, two people hold a copy
 * and one of them stole it. We can't know which, so that login ends for both.
 *
 * <p>MANDATORY: always runs inside the caller's transaction, which has locked the user's row first. That way a refresh
 * and "log this person out everywhere" can never happen at the same moment.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ApiException.class)
class RefreshTokenService {

    /** From login, however often it is refreshed. Staff log in once per working day. */
    static final Duration LOGIN_LIFETIME = Duration.ofHours(12);
    /** Two open tabs may refresh in the same moment. That is not a thief. */
    static final Duration GRACE = Duration.ofSeconds(10);

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    /** What the browser gets. Only here does the real token exist; the database has its hash. */
    record Issued(String token, UUID loginId, Instant expiresAt) {}

    private final RefreshTokenRepository tokens;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    RefreshTokenService(RefreshTokenRepository tokens, Clock clock) {
        this.tokens = tokens;
        this.clock = clock;
    }

    /** The first token of a new login. */
    Issued startLogin(long userId) {
        var now = clock.instant();
        tokens.deleteExpired(now);
        return issue(userId, UUID.randomUUID(), now.plus(LOGIN_LIFETIME));
    }

    /** Whose token this is. Empty when nobody has it (any more). */
    Optional<Long> ownerOf(String token) {
        return tokens.findUserId(hash(token));
    }

    /** Trades a token for the next one. The new one ends when the login ends, not 12 hours from now. */
    Issued rotate(long userId, String token) {
        var now = clock.instant();
        var old = tokens.findByTokenHash(hash(token)).orElseThrow(ApiException::notAuthenticated);
        if (old.isExpiredAt(now)) {
            tokens.deleteLogin(old.getLoginId());
            throw ApiException.notAuthenticated();
        }
        if (old.wasReplacedBefore(now.minus(GRACE))) {
            log.warn("A used refresh token of user {} came back. Ending that login.", userId);
            tokens.deleteLogin(old.getLoginId());
            throw ApiException.notAuthenticated();
        }
        old.markReplaced(now);
        return issue(userId, old.getLoginId(), old.getExpiresAt());
    }

    void endLogin(String token) {
        tokens.findByTokenHash(hash(token)).ifPresent(t -> tokens.deleteLogin(t.getLoginId()));
    }

    void endAllLogins(long userId) {
        tokens.deleteAllOf(userId);
    }

    void endOtherLogins(long userId, UUID keep) {
        tokens.deleteOtherLogins(userId, keep);
    }

    private Issued issue(long userId, UUID loginId, Instant expiresAt) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new RefreshToken(userId, loginId, hash(token), expiresAt));
        return new Issued(token, loginId, expiresAt);
    }

    /** A fast hash is enough here: the token is 256 random bits, so nobody can guess it as they could a password. */
    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java has SHA-256", e);
        }
    }
}
