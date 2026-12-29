package com.dentistry.identity.internal;

import com.dentistry.identity.Language;
import com.dentistry.identity.Role;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * On a brand-new install there are no users, so nobody could log in. If the user table is empty,
 * create the first admin from ADMIN_USERNAME / ADMIN_PASSWORD. Does nothing once any user exists.
 */
@Component
class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String username;
    private final String password;

    AdminBootstrap(UserRepository users, PasswordEncoder encoder,
                   @Value("${dentistry.bootstrap.admin-username:}") String username,
                   @Value("${dentistry.bootstrap.admin-password:}") String password) {
        this.users = users;
        this.encoder = encoder;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) return;
        if (username == null || username.isBlank() || password == null || password.length() < Passwords.MIN_LENGTH) {
            log.warn("No users exist. Set ADMIN_USERNAME and ADMIN_PASSWORD (at least {} characters) "
                    + "to create the first admin.", Passwords.MIN_LENGTH);
            return;
        }
        if (Passwords.isTooLong(password)) {
            log.warn("ADMIN_PASSWORD is too long: at most {} bytes. Choose a shorter one to create the first admin.",
                    Passwords.MAX_BYTES);
            return;
        }
        if (password.startsWith("change-me")) {
            log.warn("ADMIN_PASSWORD is still the example value from .env.example. "
                    + "Set your own password to create the first admin.");
            return;
        }
        users.save(User.create(username, "Administrator", encoder.encode(password), Language.AR,
                Set.of(Role.ADMIN), Set.of()));
        log.info("Created first admin account '{}'", User.normalizeUsername(username));
    }
}
