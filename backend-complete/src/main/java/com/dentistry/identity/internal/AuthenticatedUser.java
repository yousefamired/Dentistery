package com.dentistry.identity.internal;

import java.security.Principal;
import java.util.UUID;

/**
 * The logged-in user, as read from the access token.
 *
 * @param loginId which login this is. All refresh tokens of one login carry the same id, so changing the password
 *                can log out every other device and keep this one.
 */
record AuthenticatedUser(long id, String username, UUID loginId) implements Principal {

    @Override
    public String getName() {
        return username;
    }
}
