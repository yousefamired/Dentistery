package com.dentistry.identity.internal;

import static com.dentistry.TestRequests.xsrf;
import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.AtTheSameTime;
import com.dentistry.identity.Role;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

/** Decision 4: 12 hours from login, a new token at every use, and a used one that comes back ends that login. */
class RefreshTokenIntegrationTest extends ApiTest {

    @Autowired TransactionTemplate transaction;
    Person ahmed;

    @BeforeEach
    void setUp() {
        ahmed = person("ahmed", Role.DENTIST);
    }

    @Test
    void loginSetsACookieThatOnlyTheLoginAddressesReceive() {
        Cookie cookie = login("ahmed", PASSWORD).ok().response().getCookie("refresh_token");

        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getPath()).isEqualTo("/api/auth");
        assertThat(cookie.getAttribute("SameSite")).isEqualTo("Strict");
        assertThat(cookie.getMaxAge()).isEqualTo(12 * 60 * 60);
        assertThat(cookie.getSecure()).isFalse(); // plain http here; behind Caddy it is true, see below
    }

    @Test
    void theCookieIsSecureBehindHttps() {
        var request = MockMvcRequestBuilders.post("/api/auth/login").with(xsrf()).secure(true)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("username", "ahmed", "password", PASSWORD)));
        assertThat(send(null, request).ok().response().getCookie("refresh_token").getSecure()).isTrue();
    }

    /** Somebody who reads the database must not be able to log in with what they find. */
    @Test
    void theDatabaseHoldsOnlyAHash() {
        String token = refreshTokenOf(login("ahmed", PASSWORD));
        assertThat(jdbc.queryForList("select token_hash from refresh_token", String.class))
                .containsExactly(RefreshTokenService.hash(token)).doesNotContain(token);
    }

    @Test
    void refreshGivesNewTokensWithTheRightsOfNow() {
        String first = refreshTokenOf(login("ahmed", PASSWORD));
        jdbc.update("insert into user_permission values (?, 'FINANCE_VIEW')", ahmed.id());

        Answer answer = refresh(first).ok();

        assertThat(refreshTokenOf(answer)).isNotEqualTo(first);
        assertThat(answer.<List<String>>at("$.permissions")).containsExactly("FINANCE_VIEW");
        assertThat(answer.<String>at("$.accessToken")).isNotBlank();
    }

    /** Two tabs: one asks for a new token while the other logs out. The new token must not outlive the logout. */
    @Test
    void aRefreshThatIsRunningDoesNotSurviveTheLogout() {
        String token = refreshTokenOf(login("ahmed", PASSWORD));
        AtTheSameTime.sendWhileHeld("select 1 from app_user for update", jdbc, transaction,
                List.of(() -> refresh(token), () -> logout(token)));
        assertThat(jdbc.queryForObject("select count(*) from refresh_token", Integer.class)).isZero();
    }

    @Test
    void aTokenThatIsUsedTwiceEndsThatLogin() {
        String stolen = refreshTokenOf(login("ahmed", PASSWORD));
        String current = refreshTokenOf(refresh(stolen).ok());
        String otherDevice = refreshTokenOf(login("ahmed", PASSWORD));
        clock.forward(Duration.ofSeconds(11));

        refresh(stolen).refused(401, "not_authenticated");

        refresh(current).refused(401, "not_authenticated"); // the thief may be the one with the newer token
        refresh(otherDevice).ok(); // another login has nothing to do with it
    }

    /** Two tabs that wake up together send the same token. */
    @Test
    void twoTabsAtTheSameMomentAreNoThief() throws Exception {
        String token = refreshTokenOf(login("ahmed", PASSWORD));
        List<Callable<Integer>> tabs = List.of(() -> refresh(token).status(), () -> refresh(token).status());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var statuses = new ArrayList<Integer>();
            for (var result : pool.invokeAll(tabs)) statuses.add(result.get());
            assertThat(statuses).containsExactly(200, 200);
        }
    }

    @Test
    void itEndsTwelveHoursAfterLoginHoweverOftenItIsUsed() {
        String token = refreshTokenOf(login("ahmed", PASSWORD));
        clock.forward(Duration.ofHours(11));
        token = refreshTokenOf(refresh(token).ok());
        clock.forward(Duration.ofMinutes(59));
        token = refreshTokenOf(refresh(token).ok());
        clock.forward(Duration.ofMinutes(1));

        refresh(token).refused(401, "not_authenticated");
    }

    @Test
    void withoutACookieItIs401() {
        send(null, MockMvcRequestBuilders.post("/api/auth/refresh").with(xsrf())).refused(401, "not_authenticated");
        refresh("invented").refused(401, "not_authenticated");
    }

    /** The browser sends the cookie by itself, so another website must not be able to use it. */
    @Test
    void refreshAndLogoutNeedTheCsrfToken() {
        String token = refreshTokenOf(login("ahmed", PASSWORD));
        for (String url : List.of("/api/auth/refresh", "/api/auth/logout")) {
            send(null, MockMvcRequestBuilders.post(url).cookie(new Cookie("refresh_token", token)))
                    .refused(403, "forbidden");
        }
    }

    @Test
    void logoutEndsTheLoginAndClearsTheCookie() {
        String token = refreshTokenOf(login("ahmed", PASSWORD));

        Answer answer = logout(token);

        assertThat(answer.status()).isEqualTo(204);
        assertThat(answer.response().getCookie("refresh_token").getMaxAge()).isZero();
        refresh(token).refused(401, "not_authenticated");
    }

    @Test
    void logoutWithoutALoginIsFine() {
        assertThat(send(null, MockMvcRequestBuilders.post("/api/auth/logout").with(xsrf())).status()).isEqualTo(204);
    }

    @Test
    void somebodyWhoLeftCannotRefresh() {
        String token = refreshTokenOf(login("ahmed", PASSWORD));
        jdbc.update("update app_user set active = false");
        refresh(token).refused(401, "not_authenticated");
    }

    /** Somebody who changes their password expects their other devices to be logged out, but not this one. */
    @Test
    void aNewPasswordEndsTheOtherLogins() {
        Answer here = login("ahmed", PASSWORD);
        String otherDevice = refreshTokenOf(login("ahmed", PASSWORD));

        var request = MockMvcRequestBuilders.put("/api/me/password")
                .header("Authorization", "Bearer " + here.<String>at("$.accessToken"))
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("currentPassword", PASSWORD, "newPassword", "new-password-1")));
        assertThat(send(null, request).status()).isEqualTo(204);

        refresh(otherDevice).refused(401, "not_authenticated");
        refresh(refreshTokenOf(here)).ok();
    }

    @Test
    void oldTokensAreCleanedUpAtTheNextLogin() {
        login("ahmed", PASSWORD);
        clock.forward(Duration.ofHours(12));
        login("ahmed", PASSWORD);
        assertThat(jdbc.queryForObject("select count(*) from refresh_token", Long.class)).isEqualTo(1);
    }

    private Answer refresh(String token) {
        return send(null, MockMvcRequestBuilders.post("/api/auth/refresh").with(xsrf())
                .cookie(new Cookie("refresh_token", token)));
    }

    private Answer logout(String token) {
        return send(null, MockMvcRequestBuilders.post("/api/auth/logout").with(xsrf())
                .cookie(new Cookie("refresh_token", token)));
    }

    private static String refreshTokenOf(Answer answer) {
        return answer.ok().response().getCookie("refresh_token").getValue();
    }
}
