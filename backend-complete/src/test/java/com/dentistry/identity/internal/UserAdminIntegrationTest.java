package com.dentistry.identity.internal;

import static com.dentistry.TestRequests.xsrf;
import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Accounts, managed by the admin. */
class UserAdminIntegrationTest extends ApiTest {

    Person admin;

    @BeforeEach
    void setUp() {
        admin = person("boss", Role.ADMIN);
    }

    Answer create(String username, String password, List<String> roles, List<String> permissions) {
        return post(admin, "/api/users", Map.of("username", username, "fullName", username + " Full",
                "password", password, "language", "ar", "roles", roles, "permissions", permissions));
    }

    Answer update(long id, List<String> roles, List<String> permissions, boolean active) {
        return put(admin, "/api/users/" + id, Map.of("fullName", "New Name", "language", "ar",
                "roles", roles, "permissions", permissions, "active", active));
    }

    @Test
    void onlyTheAdminGetsIn() {
        get(person("reception", Role.RECEPTIONIST), "/api/users").refused(403, "forbidden");
        get(person("sara", Role.DENTIST, Permission.values()), "/api/users").refused(403, "forbidden");
    }

    @Test
    void adminListsUsersSortedByFullName() {
        person("zeinab", Role.ASSISTANT);
        person("amr", Role.DENTIST);
        assertThat(get(admin, "/api/users").ok().<List<String>>at("$[*].username")).containsExactly("amr", "boss", "zeinab");
    }

    @Test
    void adminCreatesUserWithTwoRoles() {
        var mona = create("mona", "mona-pass-1", List.of("RECEPTIONIST", "ASSISTANT"), List.of());
        assertThat(mona.status()).isEqualTo(201);
        assertThat(mona.<List<String>>at("$.roles")).hasSize(2);
        assertThat(mona.<Boolean>at("$.active")).isTrue();
        login("mona", "mona-pass-1").ok();
    }

    @Test
    void usernamesDifferingOnlyByCaseAreDuplicates() {
        create("Ahmed", "ahmed-pass-1", List.of("DENTIST"), List.of()).ok();
        create("ahmed", "ahmed-pass-2", List.of("DENTIST"), List.of()).refused(409, "username_taken");
    }

    @Test
    void theSameNameInTheSameSecond() throws Exception {
        tokenOf(admin);
        Callable<Integer> add = () -> create("ahmed", "ahmed-pass-1", List.of("DENTIST"), List.of()).status();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = pool.invokeAll(List.of(add, add));
            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(201, 409);
        }
    }

    @Test
    void whatIsRefused() {
        create("mona", "1234567", List.of("RECEPTIONIST"), List.of()).refused(400, "weak_password");
        create("mona", "mona-pass-1", List.of("RECEPTIONIST"), List.of("FINANCE_VIEW")).refused(400, "invalid_access");
        create("mona", "mona-pass-1", List.of(), List.of()).refused(400, "validation_failed");
        create("mona", "ك".repeat(40), List.of("RECEPTIONIST"), List.of()).refused(400, "validation_failed");
        post(admin, "/api/users", """
                {"username":"mona","fullName":"Mona","password":"mona-pass-1","language":"ar","roles":[null]}""")
                .refused(400, "validation_failed");
    }

    /** A forgotten "active" must not quietly lock somebody out. */
    @Test
    void activeMustBeSaid() {
        var omar = person("omar", Role.DENTIST);
        var body = new HashMap<String, Object>(Map.of("fullName", "Omar", "language", "ar", "roles", List.of("DENTIST")));
        put(admin, "/api/users/" + omar.id(), body).refused(400, "validation_failed");
        body.put("active", true);
        put(admin, "/api/users/" + omar.id(), body).ok();
    }

    @Test
    void theLastAdminStays() {
        update(admin.id(), List.of("DENTIST"), List.of(), true).refused(409, "last_admin");
        update(admin.id(), List.of("ADMIN"), List.of(), false).refused(409, "last_admin");

        var second = person("boss2", Role.ADMIN);
        assertThat(update(second.id(), List.of("ADMIN"), List.of(), false).ok().<Boolean>at("$.active")).isFalse();
    }

    @Test
    void twoAdminsCannotSwitchEachOtherOff() throws Exception {
        twoAdminsChangeEachOther(Map.of("fullName", "Off", "language", "ar", "roles", List.of("ADMIN"), "active", false));
    }

    @Test
    void twoAdminsCannotTakeTheRoleFromEachOther() throws Exception {
        twoAdminsChangeEachOther(Map.of("fullName", "No admin", "language", "ar", "roles", List.of("DENTIST"), "active", true));
    }

    /** At the same moment. Only one of them may succeed. */
    private void twoAdminsChangeEachOther(Map<String, Object> change) throws Exception {
        var second = person("boss2", Role.ADMIN);
        tokenOf(admin);
        tokenOf(second);
        List<Callable<Integer>> both = List.of(
                () -> put(admin, "/api/users/" + second.id(), change).status(),
                () -> put(second, "/api/users/" + admin.id(), change).status());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = pool.invokeAll(both);
            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(200, 409);
        }
    }

    @Test
    void unknownUserIs404() {
        update(999_999, List.of("DENTIST"), List.of(), true).refused(404, "user_not_found");
    }

    @Test
    void aDeactivatedUserCannotStayLoggedIn() {
        var reception = person("reception", Role.RECEPTIONIST);
        Cookie login = login("reception", PASSWORD).ok().response().getCookie("refresh_token");
        update(reception.id(), List.of("RECEPTIONIST"), List.of(), false).ok();
        refresh(login).refused(401, "not_authenticated");
        login("reception", PASSWORD).refused(401, "invalid_credentials");
    }

    /** Decision 1: no logout needed. The next access token brings the new rights. */
    @Test
    void newRightsArriveWithTheNextToken() {
        var omar = person("omar", Role.DENTIST);
        Cookie login = login("omar", PASSWORD).ok().response().getCookie("refresh_token");
        update(omar.id(), List.of("DENTIST"), List.of("FINANCE_VIEW"), true).ok();
        assertThat(refresh(login).ok().<List<String>>at("$.permissions")).containsExactly("FINANCE_VIEW");
    }

    /** A lock that already ran out must not show as "Locked until ..." forever. */
    @Test
    void onlyCurrentLocksAreShown() {
        person("old", Role.DENTIST);
        person("now", Role.DENTIST);
        jdbc.update("update app_user set locked_until = '2027-01-04 06:00+00' where username = 'old'");
        jdbc.update("update app_user set locked_until = '2027-01-04 07:10+00' where username = 'now'");
        var list = get(admin, "/api/users").ok();
        assertThat(list.<List<Object>>at("$[?(@.username == 'old')].lockedUntil")).containsOnlyNulls();
        assertThat(list.<List<Object>>at("$[?(@.username == 'now')].lockedUntil")).doesNotContainNull();
    }

    @Test
    void passwordResetUnlocksAndEndsLogins() {
        var omar = person("omar", Role.DENTIST);
        Cookie login = login("omar", PASSWORD).ok().response().getCookie("refresh_token");
        for (int i = 0; i < 5; i++) login("omar", "wrong");

        assertThat(post(admin, "/api/users/" + omar.id() + "/password-reset", Map.of("newPassword", "brand-new-pass")).status())
                .isEqualTo(204);

        refresh(login).refused(401, "not_authenticated");
        login("omar", "brand-new-pass").ok();
    }

    private Answer refresh(Cookie cookie) {
        return send(null, MockMvcRequestBuilders.post("/api/auth/refresh").with(xsrf()).cookie(cookie));
    }
}
