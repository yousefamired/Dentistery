package com.dentistry.identity;

import java.util.Set;

/** Who is making the current request. Other modules use this instead of Spring Security types. */
public record CurrentUser(long id, String username, Set<Role> roles, Set<Permission> permissions) {

    public boolean hasRole(Role role) {
        return roles.contains(role);
    }

    public boolean hasPermission(Permission permission) {
        return permissions.contains(permission);
    }
}
