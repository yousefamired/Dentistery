package com.dentistry.identity.internal;

import static com.dentistry.TestRequests.xsrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dentistry.TestcontainersConfiguration;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import jakarta.servlet.http.Cookie;
import java.util.Set;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class UserAdminIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    IdentityTestSupport support;
    User admin;
    Cookie adminSession;

    @BeforeEach
    void setUp() throws Exception {
        support = new IdentityTestSupport(users, encoder, jdbc, mvc);
        support.clean();
        admin = support.createUser("boss", "admin-pass", Set.of(Role.ADMIN), Set.of());
        adminSession = support.login("boss", "admin-pass");
    }

    ResultActions createUser(String json) throws Exception {
        return mvc.perform(post("/api/users").with(xsrf()).cookie(adminSession)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    ResultActions updateUser(long id, String json) throws Exception {
        return mvc.perform(put("/api/users/" + id).with(xsrf()).cookie(adminSession)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    static String newUser(String username, String password, String roles, String permissions) {
        return """
                {"username":"%s","fullName":"%s Full","password":"%s","language":"ar",
                 "roles":[%s],"permissions":[%s]}""".formatted(username, username, password, roles, permissions);
    }

    static String update(String fullName, String roles, String permissions, boolean active) {
        return """
                {"fullName":"%s","language":"ar","roles":[%s],"permissions":[%s],"active":%s}"""
                .formatted(fullName, roles, permissions, active);
    }

    @Test
    void nonAdminGets403() throws Exception {
        support.createUser("reception", "reception-pass", Set.of(Role.RECEPTIONIST), Set.of());
        var session = support.login("reception", "reception-pass");
        mvc.perform(get("/api/users").cookie(session)).andExpect(status().isForbidden());
    }

    @Test
    void adminListsUsersSortedByFullName() throws Exception {
        support.createUser("zeinab", "zeinab-pass", Set.of(Role.ASSISTANT), Set.of()); // "zeinab Name"
        support.createUser("amr", "amr-pass-1", Set.of(Role.DENTIST), Set.of());       // "amr Name"
        mvc.perform(get("/api/users").cookie(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].username", Matchers.contains("amr", "boss", "zeinab")));
    }

    @Test
    void adminCreatesUserWithTwoRoles() throws Exception {
        createUser(newUser("mona", "mona-pass-1", "\"RECEPTIONIST\",\"ASSISTANT\"", ""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("mona"))
                .andExpect(jsonPath("$.roles", Matchers.hasSize(2)))
                .andExpect(jsonPath("$.active").value(true));
        support.login("mona", "mona-pass-1");
    }

    @Test
    void usernamesDifferingOnlyByCaseAreDuplicates() throws Exception {
        createUser(newUser("Ahmed", "ahmed-pass-1", "\"DENTIST\"", "")).andExpect(status().isCreated());
        createUser(newUser("ahmed", "ahmed-pass-2", "\"DENTIST\"", ""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("username_taken"));
    }

    @Test
    void shortPasswordRejected() throws Exception {
        createUser(newUser("mona", "1234567", "\"RECEPTIONIST\"", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("weak_password"));
    }

    @Test
    void financeViewForReceptionistRejected() throws Exception {
        createUser(newUser("mona", "mona-pass-1", "\"RECEPTIONIST\"", "\"FINANCE_VIEW\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_access"));
    }

    @Test
    void missingRolesIsValidationError() throws Exception {
        createUser(newUser("mona", "mona-pass-1", "", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }

    @Test
    void cannotRemoveAdminRoleFromLastAdmin() throws Exception {
        updateUser(admin.getId(), update("Boss", "\"DENTIST\"", "", true))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("last_admin"));
    }

    @Test
    void cannotDeactivateLastAdmin() throws Exception {
        updateUser(admin.getId(), update("Boss", "\"ADMIN\"", "", false))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("last_admin"));
    }

    @Test
    void secondAdminCanBeDeactivated() throws Exception {
        var second = support.createUser("boss2", "admin-pass-2", Set.of(Role.ADMIN), Set.of());
        updateUser(second.getId(), update("Boss Two", "\"ADMIN\"", "", false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void unknownUserIs404() throws Exception {
        updateUser(999_999, update("Nobody", "\"DENTIST\"", "", true))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("user_not_found"));
    }

    @Test
    void deactivatedUsersSessionStopsWorking() throws Exception {
        var reception = support.createUser("reception", "reception-pass", Set.of(Role.RECEPTIONIST), Set.of());
        var session = support.login("reception", "reception-pass");
        updateUser(reception.getId(), update("Reception", "\"RECEPTIONIST\"", "", false)).andExpect(status().isOk());
        mvc.perform(get("/api/me").cookie(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void roleChangeEndsSession() throws Exception {
        var dentist = support.createUser("dr.omar", "omar-pass-1", Set.of(Role.DENTIST), Set.of());
        var oldSession = support.login("dr.omar", "omar-pass-1");
        updateUser(dentist.getId(), update("Dr Omar", "\"DENTIST\"", "\"FINANCE_VIEW\"", true))
                .andExpect(status().isOk());
        mvc.perform(get("/api/me").cookie(oldSession)).andExpect(status().isUnauthorized());
        var newSession = support.login("dr.omar", "omar-pass-1");
        mvc.perform(get("/api/me").cookie(newSession))
                .andExpect(jsonPath("$.permissions", Matchers.contains("FINANCE_VIEW")));
    }

    @Test
    void nameChangeKeepsSession() throws Exception {
        var dentist = support.createUser("dr.omar", "omar-pass-1", Set.of(Role.DENTIST), Set.of());
        var session = support.login("dr.omar", "omar-pass-1");
        updateUser(dentist.getId(), update("Dr Omar Hassan", "\"DENTIST\"", "", true)).andExpect(status().isOk());
        mvc.perform(get("/api/me").cookie(session)).andExpect(status().isOk());
    }

    /** Review finding: a lock that already ran out must not show as "Locked until ..." forever. */
    @Test
    void onlyCurrentLocksAreShown() throws Exception {
        support.createUser("dr.old", "old-pass-12", Set.of(Role.DENTIST), Set.of());
        support.createUser("dr.now", "now-pass-12", Set.of(Role.DENTIST), Set.of());
        jdbc.update("update app_user set locked_until = now() - interval '1 hour' where username = 'dr.old'");
        jdbc.update("update app_user set locked_until = now() + interval '10 minutes' where username = 'dr.now'");
        mvc.perform(get("/api/users").cookie(adminSession))
                .andExpect(jsonPath("$[?(@.username == 'dr.old')].lockedUntil", Matchers.contains(Matchers.nullValue())))
                .andExpect(jsonPath("$[?(@.username == 'dr.now')].lockedUntil", Matchers.contains(Matchers.notNullValue())));
    }

    @Test
    void passwordResetUnlocksAndEndsSessions() throws Exception {
        var dentist = support.createUser("dr.omar", "omar-pass-1", Set.of(Role.DENTIST), Set.of(Permission.FINANCE_VIEW));
        var oldSession = support.login("dr.omar", "omar-pass-1");
        jdbc.update("update app_user set locked_until = now() + interval '10 minutes' where username = 'dr.omar'");

        mvc.perform(post("/api/users/" + dentist.getId() + "/password-reset").with(xsrf()).cookie(adminSession)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\":\"brand-new-pass\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/me").cookie(oldSession)).andExpect(status().isUnauthorized());
        support.login("dr.omar", "brand-new-pass");
    }
}
