package com.dentistry.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.TestcontainersConfiguration;
import com.dentistry.identity.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class AdminBootstrapTest {

    @Autowired UserRepository users;
    final org.springframework.security.crypto.password.PasswordEncoder encoder =
            PasswordEncoderFactories.createDelegatingPasswordEncoder();

    @Test
    void createsFirstAdminOnceWhenTableIsEmpty() {
        var bootstrap = new AdminBootstrap(users, encoder, "Admin", "first-admin-pass");
        bootstrap.run(null);
        bootstrap.run(null);

        assertThat(users.count()).isEqualTo(1);
        var admin = users.findByUsername("admin").orElseThrow();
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

    @Test
    void doesNothingWithoutProperties() {
        new AdminBootstrap(users, encoder, "", "").run(null);
        assertThat(users.count()).isZero();
    }
}
