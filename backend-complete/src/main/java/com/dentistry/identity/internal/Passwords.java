package com.dentistry.identity.internal;

import com.dentistry.shared.web.ApiException;
import java.nio.charset.StandardCharsets;

/** The password rule, in one place. */
final class Passwords {

    static final int MIN_LENGTH = 8;
    /** BCrypt reads no further than this. An Arabic letter takes 2 bytes. */
    static final int MAX_BYTES = 72;

    private Passwords() {}

    static void requireStrong(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw ApiException.badRequest("weak_password",
                    "Password must be at least " + MIN_LENGTH + " characters");
        }
        if (isTooLong(password)) {
            throw ApiException.invalid("Password must be at most " + MAX_BYTES + " bytes");
        }
    }

    static boolean isTooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES;
    }
}
