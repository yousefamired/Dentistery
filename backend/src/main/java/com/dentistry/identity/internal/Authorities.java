package com.dentistry.identity.internal;

import java.util.ArrayList;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Spring authorities for a user: ROLE_&lt;role&gt; per role, plus one per effective permission. */
final class Authorities {

    private Authorities() {}

    static List<GrantedAuthority> of(User user) {
        List<GrantedAuthority> list = new ArrayList<>();
        user.getRoles().forEach(r -> list.add(new SimpleGrantedAuthority("ROLE_" + r.name())));
        user.effectivePermissions().forEach(p -> list.add(new SimpleGrantedAuthority(p.name())));
        return list;
    }
}
