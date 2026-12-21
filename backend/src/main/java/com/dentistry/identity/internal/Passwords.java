package com.dentistry.identity.internal;

import com.dentistry.shared.web.ApiException;
import org.springframework.http.HttpStatus;

/** The password rule, in one place. */
final class Passwords {

    static final int MIN_LENGTH = 8;

    private Passwords() {}

    static void requireStrong(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "weak_password",
                    "Password must be at least " + MIN_LENGTH + " characters");
        }
    }
}
