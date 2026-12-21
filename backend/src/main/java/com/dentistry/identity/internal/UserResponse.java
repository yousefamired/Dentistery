package com.dentistry.identity.internal;

import com.dentistry.identity.Language;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.time.Instant;
import java.util.Set;

/** A user as the admin sees it. {@code permissions} are the granted ones (not the admin's implicit set). */
record UserResponse(long id, String username, String fullName, Language language, Set<Role> roles,
                    Set<Permission> permissions, boolean active, Instant lockedUntil) {

    static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getUsername(), u.getFullName(), u.getLanguage(), u.getRoles(),
                u.getPermissions(), u.isActive(), u.getLockedUntil());
    }
}
