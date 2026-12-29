package com.dentistry.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.ApiTest;
import com.dentistry.identity.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminBootstrapTest extends ApiTest {

    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;

    @Test
    void createsFirstAdminOnceWhenTableIsEmpty() {
        var bootstrap = new AdminBootstrap(users, encoder, "Admin", "first-admin-pass");
        bootstrap.run(null);
        bootstrap.run(null);

        assertThat(users.count()).isEqualTo(1);
        var admin = users.findAll().getFirst();
        assertThat(admin.getRoles()).containsExactly(Role.ADMIN);
        assertThat(admin.isActive()).isTrue();
        assertThat(encoder.matches("first-admin-pass", admin.getPasswordHash())).isTrue();
    }

    /** Review finding: a forgotten .env edit must not leave a publicly known admin password. */
    @Test
    void refusesTheExamplePlaceholderPassword() {
        new AdminBootstrap(users, encoder, "admin", "change-me-admin-password").run(null);
        assertThat(users.count()).isZero();
    }

    /** BCrypt can't read more than 72 bytes. That must be a clear message, not a crash at the first start. */
    @Test
    void refusesAPasswordThatIsTooLong() {
        new AdminBootstrap(users, encoder, "admin", "كلمة".repeat(10)).run(null);
        assertThat(users.count()).isZero();
    }

    @Test
    void doesNothingWithoutProperties() {
        new AdminBootstrap(users, encoder, "", "").run(null);
        assertThat(users.count()).isZero();
    }
}
