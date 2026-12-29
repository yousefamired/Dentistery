package com.dentistry;

import static com.dentistry.TestRequests.xsrf;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base for tests that use the app like the Angular app does: real HTTP requests, real logins, a real PostgreSQL.
 * Every test starts with an empty database and the clock on Monday 4 January 2027, 09:00 in the clinic.
 *
 * <p>All of them share one running app, which makes the whole run fast. So a test class should not add
 * {@code @MockitoBean} or properties of its own: each of those starts another app.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ApiTest.StandingClock.class})
public abstract class ApiTest {

    public static final String MONDAY = "2027-01-04";
    public static final String TUESDAY = "2027-01-05";

    @TestConfiguration
    static class StandingClock {
        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    /** Somebody who works in the clinic. The password is always {@value #PASSWORD}. */
    public record Person(long id, String username, String fullName, AtomicReference<Login> login) {}

    private record Login(String token, Instant at) {}

    public static final String PASSWORD = "good-password";

    @Autowired protected MockMvc mvc;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected JsonMapper json;
    @Autowired protected TestClock clock;
    @Autowired private ThreadPoolTaskExecutor background;

    @BeforeEach
    void emptyClinic() {
        letBackgroundWorkFinish();
        List<String> tables = jdbc.queryForList("""
                select tablename from pg_tables where schemaname = 'public'
                  and tablename not in ('flyway_schema_history', 'clinic_settings', 'receipt_counter')""", String.class);
        jdbc.execute("truncate table " + String.join(", ", tables) + " restart identity cascade");
        jdbc.update("update receipt_counter set next_number = 1");
        jdbc.update("""
                update clinic_settings set clinic_name = 'My Clinic', currency = 'EGP', default_language = 'ar',
                  overtime_multiplier = 1.00, pending_too_long_hours = 2, late_cancellation_hours = 2,
                  time_zone = 'Africa/Cairo', logo = null, logo_type = null""");
        clock.set(MONDAY + "T09:00");
    }

    /**
     * Notifications are written in the background, a moment after the answer. Without this, one from the last test could
     * arrive in the middle of this one, or stand in the way while the tables are emptied.
     */
    private void letBackgroundWorkFinish() {
        var threads = background.getThreadPoolExecutor();
        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(5))
                .until(() -> threads.getActiveCount() == 0 && threads.getQueue().isEmpty());
    }

    // ----- people -----

    protected Person person(String username, Role role, Permission... permissions) {
        return person(username, List.of(role), permissions);
    }

    /** Straight into the database, with a password that needs no slow hashing ({noop}). */
    protected Person person(String username, List<Role> roles, Permission... permissions) {
        String fullName = Character.toUpperCase(username.charAt(0)) + username.substring(1);
        Long id = jdbc.queryForObject("""
                insert into app_user (username, full_name, password_hash, language) values (?, ?, ?, 'en') returning id""",
                Long.class, username, fullName, "{noop}" + PASSWORD);
        roles.forEach(r -> jdbc.update("insert into user_role values (?, ?)", id, r.name()));
        for (Permission p : permissions) jdbc.update("insert into user_permission values (?, ?)", id, p.name());
        return new Person(id, username, fullName, new AtomicReference<>());
    }

    // ----- requests -----

    /** {@code who} = null: nobody is logged in. */
    protected Answer get(Person who, String url) {
        return send(who, HttpMethod.GET, url, null);
    }

    protected Answer post(Person who, String url, Object body) {
        return send(who, HttpMethod.POST, url, body);
    }

    protected Answer post(Person who, String url) {
        return send(who, HttpMethod.POST, url, null);
    }

    protected Answer put(Person who, String url, Object body) {
        return send(who, HttpMethod.PUT, url, body);
    }

    protected Answer delete(Person who, String url) {
        return send(who, HttpMethod.DELETE, url, null);
    }

    /** {@code body} is a Map or List, or a String that is already JSON. */
    protected Answer send(Person who, HttpMethod method, String url, Object body) {
        var request = request(method, url);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON)
                    .content(body instanceof String text ? text : json.writeValueAsString(body));
        }
        return send(who, request);
    }

    protected Answer send(Person who, AbstractMockHttpServletRequestBuilder<?> request) {
        if (who != null) request.header("Authorization", "Bearer " + tokenOf(who));
        try {
            return new Answer(mvc.perform(request).andReturn().getResponse());
        } catch (Exception e) {
            throw new AssertionError("The request failed inside the server", e);
        }
    }

    /** Logs in through the real endpoint. Logs in again when the test moved the clock and the token ran out. */
    protected String tokenOf(Person who) {
        Login old = who.login().get();
        boolean good = old != null && !clock.instant().isBefore(old.at())
                && clock.instant().isBefore(old.at().plus(Duration.ofMinutes(4)));
        if (!good) who.login().set(new Login(login(who.username(), PASSWORD).ok().at("$.accessToken"), clock.instant()));
        return who.login().get().token();
    }

    protected Answer login(String username, String password) {
        return send(null, request(HttpMethod.POST, "/api/auth/login").with(xsrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", username, "password", password))));
    }
}
