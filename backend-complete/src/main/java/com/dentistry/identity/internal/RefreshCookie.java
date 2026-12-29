package com.dentistry.identity.internal;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * The cookie that carries the refresh token. HttpOnly: JavaScript can't read it. SameSite=Strict: other websites
 * can't make the browser send it. Path: only login, refresh and logout receive it.
 */
@Component
class RefreshCookie {

    static final String NAME = "refresh_token";
    static final String PATH = "/api/auth";

    private final Clock clock;

    RefreshCookie(Clock clock) {
        this.clock = clock;
    }

    ResponseCookie with(String token, Instant expiresAt, HttpServletRequest request) {
        return build(token, Duration.between(clock.instant(), expiresAt), request);
    }

    /** A cookie that is over at once: this is how a server deletes one. */
    ResponseCookie cleared(HttpServletRequest request) {
        return build("", Duration.ZERO, request);
    }

    private static ResponseCookie build(String value, Duration maxAge, HttpServletRequest request) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(request.isSecure()) // true behind Caddy; false on http://localhost while developing
                .sameSite("Strict")
                .path(PATH)
                .maxAge(maxAge)
                .build();
    }
}
