package com.dentistry.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dentistry.identity.Language;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import com.dentistry.shared.web.ApiException;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

class SecurityContextCurrentUserProviderTest {

    final SecurityContextCurrentUserProvider provider = new SecurityContextCurrentUserProvider();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void readsRolesAndPermissionsOfLoggedInUser() {
        var user = User.create("sara", "Sara", "h", Language.EN,
                Set.of(Role.DENTIST, Role.ASSISTANT), Set.of(Permission.FINANCE_VIEW));
        ReflectionTestUtils.setField(user, "id", 7L);
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new AuthenticatedUser(7L, "sara", UUID.randomUUID()), null, Authorities.of(user)));

        var current = provider.current();

        assertThat(current.id()).isEqualTo(7L);
        assertThat(current.username()).isEqualTo("sara");
        assertThat(current.roles()).containsExactlyInAnyOrder(Role.DENTIST, Role.ASSISTANT);
        assertThat(current.permissions()).containsExactly(Permission.FINANCE_VIEW);
    }

    @Test
    void nobodyLoggedInIs401() {
        assertThatThrownBy(provider::current)
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("not_authenticated"));
    }
}
