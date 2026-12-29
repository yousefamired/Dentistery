package com.dentistry.identity.internal;

import com.dentistry.identity.Language;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.util.Set;

/** The logged-in user as the frontend sees it. {@code permissions} are the effective ones. */
record MeResponse(long id, String username, String fullName, Language language,
                  Set<Role> roles, Set<Permission> permissions) {

    static MeResponse from(User user) {
        return new MeResponse(user.getId(), user.getUsername(), user.getFullName(), user.getLanguage(),
                user.getRoles(), user.effectivePermissions());
    }
}
