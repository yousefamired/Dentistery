package com.dentistry.identity.internal;

import java.io.Serializable;
import java.security.Principal;

/**
 * What we keep in the session about the logged-in user. {@link #getName()} is the username, which is
 * what Spring Session indexes sessions by, so {@link SessionRevoker} can find all of a user's sessions.
 */
record AuthenticatedUser(long id, String username) implements Principal, Serializable {

    @Override
    public String getName() {
        return username;
    }
}
