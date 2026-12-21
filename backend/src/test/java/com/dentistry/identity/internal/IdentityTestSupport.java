package com.dentistry.identity.internal;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dentistry.identity.Language;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import jakarta.servlet.http.Cookie;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/** Shared helpers for identity integration tests: clean tables, seed users, log in. */
class IdentityTestSupport {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;
    private final MockMvc mvc;

    IdentityTestSupport(UserRepository users, PasswordEncoder encoder, JdbcTemplate jdbc, MockMvc mvc) {
        this.users = users;
        this.encoder = encoder;
        this.jdbc = jdbc;
        this.mvc = mvc;
    }

    void clean() {
        jdbc.update("delete from spring_session");
        jdbc.update("delete from user_permission");
        jdbc.update("delete from user_role");
        jdbc.update("delete from app_user");
    }

    User createUser(String username, String password, Set<Role> roles, Set<Permission> permissions) {
        return users.saveAndFlush(
                User.create(username, username + " Name", encoder.encode(password), Language.AR, roles, permissions));
    }

    /** Logs in and returns the session cookie. */
    Cookie login(String username, String password) throws Exception {
        var result = mvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(username, password)))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getCookie("SESSION");
    }

    static String loginJson(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }
}
