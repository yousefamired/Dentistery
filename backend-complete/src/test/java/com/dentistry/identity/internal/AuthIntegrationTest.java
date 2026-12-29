package com.dentistry.identity.internal;

import static com.dentistry.TestRequests.xsrf;
import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Logging in, the lock after wrong passwords, and what people do to their own account. */
class AuthIntegrationTest extends ApiTest {

    Person ahmed;

    @BeforeEach
    void setUp() {
        ahmed = person("ahmed", Role.DENTIST);
    }

    @Test
    void correctPasswordReturnsMe() {
        var me = login(" Ahmed ", PASSWORD).ok();
        assertThat(me.<String>at("$.username")).isEqualTo("ahmed");
        assertThat(me.<String>at("$.language")).isEqualTo("en");
        assertThat(me.<List<String>>at("$.roles")).containsExactly("DENTIST");
    }

    @Test
    void unknownUserAndWrongPasswordGiveIdenticalBodies() {
        var wrongPassword = login("ahmed", "wrong").refused(401, "invalid_credentials");
        var unknownUser = login("nobody", "wrong").refused(401, "invalid_credentials");
        assertThat(unknownUser.body()).isEqualTo(wrongPassword.body());
    }

    @Test
    void inactiveUserCannotLogIn() {
        jdbc.update("update app_user set active = false where username = 'ahmed'");
        login("ahmed", PASSWORD).refused(401, "invalid_credentials");
    }

    @Test
    void fiveFailuresLockForFifteenMinutes() {
        for (int i = 0; i < 5; i++) login("ahmed", "wrong").refused(401, "invalid_credentials");

        assertThat(login("ahmed", PASSWORD).refused(423, "account_locked").has("$.lockedUntil")).isTrue();

        clock.forward(User.LOCK_DURATION);
        login("ahmed", PASSWORD).ok();
    }

    /** Without a row lock, parallel attempts overwrite each other's counter. */
    @Test
    void parallelWrongPasswordsStillLockTheAccount() throws Exception {
        List<Callable<Integer>> attempts = IntStream.range(0, 8)
                .<Callable<Integer>>mapToObj(i -> () -> login("ahmed", "wrong").status()).toList();
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var result : pool.invokeAll(attempts)) result.get();
        }
        login("ahmed", PASSWORD).refused(423, "account_locked");
    }

    @Test
    void withoutATokenItIs401WithACode() {
        get(null, "/api/me").refused(401, "not_authenticated");
        get(null, "/api/anything").refused(401, "not_authenticated");
    }

    /** The app opens with GET /api/me. Its answer brings the cookie that the login needs, even when it is a 401. */
    @Test
    void csrfCookieIsIssuedOnFirstRequest() {
        var cookie = get(null, "/api/me").response().getCookie("XSRF-TOKEN");
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isFalse();
    }

    @Test
    void loginWithoutCsrfTokenIsForbidden() {
        send(null, MockMvcRequestBuilders.post("/api/auth/login").contentType("application/json")
                .content(json.writeValueAsString(Map.of("username", "ahmed", "password", PASSWORD))))
                .refused(403, "forbidden");
    }

    @Test
    void theServerKeepsNoSession() {
        assertThat(login("ahmed", PASSWORD).ok().response().getCookie("SESSION")).isNull();
        assertThat(login("ahmed", PASSWORD).response().getCookie("JSESSIONID")).isNull();
    }

    @Test
    void meReturnsEffectivePermissions() {
        assertThat(get(person("boss", Role.ADMIN), "/api/me").ok().<List<String>>at("$.permissions"))
                .containsExactlyInAnyOrder("FINANCE_VIEW", "PAYROLL_MANAGE", "PRICE_LIST_MANAGE", "STAFF_SCHEDULE_MANAGE");
        assertThat(get(person("sara", Role.DENTIST, Permission.FINANCE_VIEW), "/api/me").ok()
                .<List<String>>at("$.permissions")).containsExactly("FINANCE_VIEW");
    }

    @Test
    void languageChangePersists() {
        put(ahmed, "/api/me/language", Map.of("language", "ar")).ok();
        assertThat(get(ahmed, "/api/me").<String>at("$.language")).isEqualTo("ar");
        put(ahmed, "/api/me/language", Map.of("language", "fr")).refused(400, "validation_failed");
    }

    @Test
    void passwordChangeRules() {
        change("wrong", "new-password-1").refused(400, "wrong_password");
        change(PASSWORD, "1234567").refused(400, "weak_password");
        change(PASSWORD, "ك".repeat(37)).refused(400, "validation_failed"); // 74 bytes, BCrypt takes 72
        change(PASSWORD, "new-password-1").ok();

        login("ahmed", PASSWORD).refused(401, "invalid_credentials");
        login("ahmed", "new-password-1").ok();
    }

    private Answer change(String current, String next) {
        return put(ahmed, "/api/me/password", Map.of("currentPassword", current, "newPassword", next));
    }

    @Test
    void healthIsPublic() {
        assertThat(get(null, "/actuator/health").status()).isEqualTo(200);
        get(null, "/actuator/env").refused(401, "not_authenticated");
    }

    @Test
    void aBrokenRequestIsNotAServerError() {
        send(null, MockMvcRequestBuilders.post("/api/auth/login").with(xsrf()).contentType("application/json").content("{"))
                .refused(400, "validation_failed");
        login("", "").refused(400, "validation_failed");
    }

    /** A picker needs names, not accounts. Everybody may see it. */
    @Test
    void staffListShowsActivePeopleByName() {
        person("mona", List.of(Role.RECEPTIONIST, Role.ASSISTANT));
        person("bassem", Role.DENTIST);
        jdbc.update("update app_user set active = false where username = 'bassem'");
        var assistant = person("zaki", Role.ASSISTANT);

        assertThat(get(assistant, "/api/staff").ok().<List<String>>at("$[*].fullName"))
                .containsExactly("Ahmed", "Mona", "Zaki");
        assertThat(get(assistant, "/api/staff?role=DENTIST").ok().<List<String>>at("$[*].fullName"))
                .containsExactly("Ahmed");
        get(assistant, "/api/staff?role=COOK").refused(400, "validation_failed");
    }
}
