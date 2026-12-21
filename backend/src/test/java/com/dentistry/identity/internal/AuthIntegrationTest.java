package com.dentistry.identity.internal;

import static com.dentistry.identity.internal.IdentityTestSupport.loginJson;
import static org.assertj.core.api.Assertions.assertThat;
import static com.dentistry.TestRequests.xsrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dentistry.TestcontainersConfiguration;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    IdentityTestSupport support;

    @BeforeEach
    void setUp() {
        support = new IdentityTestSupport(users, encoder, jdbc, mvc);
        support.clean();
        support.createUser("ahmed", "correct-horse", Set.of(Role.DENTIST), Set.of());
    }

    @Test
    void correctPasswordReturnsMeAndSessionCookie() throws Exception {
        mvc.perform(post("/api/auth/login").with(xsrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson("Ahmed", "correct-horse")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("ahmed"))
                .andExpect(jsonPath("$.language").value("ar"))
                .andExpect(jsonPath("$.roles", Matchers.contains("DENTIST")))
                .andExpect(cookie().exists("SESSION"))
                .andExpect(cookie().httpOnly("SESSION", true));
    }

    @Test
    void wrongPasswordReturns401InvalidCredentials() throws Exception {
        mvc.perform(post("/api/auth/login").with(xsrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson("ahmed", "wrong")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
    }

    @Test
    void unknownUserAndWrongPasswordGiveIdenticalBodies() throws Exception {
        String wrongPassword = mvc.perform(post("/api/auth/login").with(xsrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson("ahmed", "wrong")))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String unknownUser = mvc.perform(post("/api/auth/login").with(xsrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson("nobody", "wrong")))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        assertThat(unknownUser).isEqualTo(wrongPassword);
    }

    @Test
    void inactiveUserCannotLogIn() throws Exception {
        jdbc.update("update app_user set active = false where username = 'ahmed'");
        mvc.perform(post("/api/auth/login").with(xsrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson("ahmed", "correct-horse")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
    }

    @Test
    void fiveFailuresLockThenCorrectPasswordGets423() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/login").with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON).content(loginJson("ahmed", "wrong")))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").with(xsrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson("ahmed", "correct-horse")))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("account_locked"))
                .andExpect(jsonPath("$.lockedUntil").exists());
    }

    /** Review finding: without a row lock, parallel attempts overwrite each other's counter. */
    @Test
    void parallelWrongPasswordsStillLockTheAccount() throws Exception {
        int attempts = 8;
        var pool = Executors.newFixedThreadPool(attempts);
        var start = new CountDownLatch(1);
        var results = new ArrayList<Future<Integer>>();
        for (int i = 0; i < attempts; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return mvc.perform(post("/api/auth/login").with(xsrf())
                                .contentType(MediaType.APPLICATION_JSON).content(loginJson("ahmed", "wrong")))
                        .andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        for (var r : results) r.get(60, TimeUnit.SECONDS);
        pool.shutdown();

        mvc.perform(post("/api/auth/login").with(xsrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson("ahmed", "correct-horse")))
                .andExpect(status().isLocked());
    }

    @Test
    void meWithoutSessionIs401() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousRequestCreatesNoSession() throws Exception {
        mvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(cookie().doesNotExist("SESSION"));
        assertThat(jdbc.queryForObject("select count(*) from spring_session", Long.class)).isZero();
    }

    @Test
    void csrfCookieIsIssuedOnFirstRequest() throws Exception {
        mvc.perform(get("/api/me"))
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(cookie().httpOnly("XSRF-TOKEN", false));
    }

    @Test
    void meReturnsEffectivePermissionsForAdmin() throws Exception {
        support.createUser("boss", "admin-pass", Set.of(Role.ADMIN), Set.of());
        var session = support.login("boss", "admin-pass");
        mvc.perform(get("/api/me").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions", Matchers.containsInAnyOrder(
                        "FINANCE_VIEW", "PAYROLL_MANAGE", "PRICE_LIST_MANAGE", "STAFF_SCHEDULE_MANAGE")));
    }

    @Test
    void logoutEndsSession() throws Exception {
        var session = support.login("ahmed", "correct-horse");
        mvc.perform(get("/api/me").cookie(session)).andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").with(xsrf()).cookie(session)).andExpect(status().isNoContent());
        mvc.perform(get("/api/me").cookie(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void languageChangePersists() throws Exception {
        var session = support.login("ahmed", "correct-horse");
        mvc.perform(put("/api/me/language").with(xsrf()).cookie(session)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"en\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/me").cookie(session))
                .andExpect(jsonPath("$.language").value("en"));
    }

    @Test
    void passwordChangeRequiresCurrentPassword() throws Exception {
        var session = support.login("ahmed", "correct-horse");
        mvc.perform(put("/api/me/password").with(xsrf()).cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong\",\"newPassword\":\"new-password-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("wrong_password"));
    }

    @Test
    void shortNewPasswordIsRejected() throws Exception {
        var session = support.login("ahmed", "correct-horse");
        mvc.perform(put("/api/me/password").with(xsrf()).cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"correct-horse\",\"newPassword\":\"1234567\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("weak_password"));
    }

    @Test
    void passwordChangeLetsUserLogInWithNewPassword() throws Exception {
        var session = support.login("ahmed", "correct-horse");
        mvc.perform(put("/api/me/password").with(xsrf()).cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"correct-horse\",\"newPassword\":\"new-password-1\"}"))
                .andExpect(status().isNoContent());
        support.login("ahmed", "new-password-1");
    }

    /** Review finding: someone who changes their password expects their other devices to be logged out. */
    @Test
    void passwordChangeEndsOtherSessionsButKeepsThisOne() throws Exception {
        var here = support.login("ahmed", "correct-horse");
        var otherDevice = support.login("ahmed", "correct-horse");
        mvc.perform(put("/api/me/password").with(xsrf()).cookie(here)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"correct-horse\",\"newPassword\":\"new-password-1\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/me").cookie(otherDevice)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").cookie(here)).andExpect(status().isOk());
    }

    @Test
    void postWithoutCsrfTokenIsForbidden() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson("ahmed", "correct-horse")))
                .andExpect(status().isForbidden());
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void dentistAuthoritiesIncludeGrantedPermissions() throws Exception {
        support.createUser("dr.sara", "sara-pass-1", Set.of(Role.DENTIST), Set.of(Permission.FINANCE_VIEW));
        var session = support.login("dr.sara", "sara-pass-1");
        mvc.perform(get("/api/me").cookie(session))
                .andExpect(jsonPath("$.permissions", Matchers.contains("FINANCE_VIEW")));
    }
}
