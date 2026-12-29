package com.dentistry.identity.internal;

import com.dentistry.identity.Language;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.time.Instant;
import java.util.Set;

/** A user as the admin sees it. {@code permissions} are the granted ones (not the admin's implicit set). */
record UserResponse(long id, String username, String fullName, Language language, Set<Role> roles,
                    Set<Permission> permissions, boolean active, Instant lockedUntil) {

    /** {@code lockedUntil} is only filled while the lock is still running at {@code now}. */
    static UserResponse from(User u, Instant now) {
        return new UserResponse(u.getId(), u.getUsername(), u.getFullName(), u.getLanguage(), u.getRoles(),
                u.getPermissions(), u.isActive(), u.isLockedAt(now) ? u.getLockedUntil() : null);
    }
}
