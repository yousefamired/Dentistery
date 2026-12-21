package com.dentistry.identity.internal;

import com.dentistry.identity.CurrentUser;
import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import com.dentistry.shared.web.ApiException;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
class SecurityContextCurrentUserProvider implements CurrentUserProvider {

    @Override
    public CurrentUser current() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthenticatedUser principal)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "not_authenticated", "Not logged in");
        }
        Set<Role> roles = EnumSet.noneOf(Role.class);
        Set<Permission> permissions = EnumSet.noneOf(Permission.class);
        for (GrantedAuthority a : auth.getAuthorities()) {
            String name = a.getAuthority();
            if (name.startsWith("ROLE_")) {
                roles.add(Role.valueOf(name.substring(5)));
            } else {
                permissions.add(Permission.valueOf(name));
            }
        }
        return new CurrentUser(principal.id(), principal.username(), Set.copyOf(roles), Set.copyOf(permissions));
    }
}
