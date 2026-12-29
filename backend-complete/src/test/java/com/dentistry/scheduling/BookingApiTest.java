package com.dentistry.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.identity.Role;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/**
 * A small open clinic, for tests of bookings and of the messages they cause. Mona and Youssef work on Mondays and
 * Tuesdays from 10:00 to 14:00 and from 16:00 to 20:00. It is Monday, 09:00.
 */
public abstract class BookingApiTest extends ApiTest {

    private static final Set<String> VISIT_STEPS = Set.of("arrive", "start", "complete", "no-show");

    protected Person boss;
    protected Person mona;
    protected Person youssef;
    protected Person sara;
    protected Person karim;
    protected long omar;
    protected long laila;
    protected long filling;

    @BeforeEach
    void openClinic() {
        boss = person("boss", Role.ADMIN);
        mona = dentist("mona");
        youssef = dentist("youssef");
        sara = person("sara", Role.RECEPTIONIST);
        karim = person("karim", Role.ASSISTANT);
        omar = patient("Omar Hassan");
        laila = patient("Laila Ibrahim");
        filling = service("Filling", true);
    }

    /** A message that is still on its way would arrive in the next test. */
    @AfterEach
    void waitForMessages() {
        messagesHaveArrived();
    }

    // ----- what is in the clinic -----

    private Person dentist(String username) {
        Person dentist = person(username, Role.DENTIST);
        jdbc.update("insert into weekly_pattern (user_id, effective_from) values (?, '2026-01-01')", dentist.id());
        jdbc.update("""
                insert into weekly_pattern_hours (pattern_id, weekday, from_time, to_time)
                select p.id, d.weekday, h.from_time, h.to_time from weekly_pattern p
                  cross join (values ('MONDAY'), ('TUESDAY')) d (weekday)
                  cross join (values (time '10:00', time '14:00'), (time '16:00', time '20:00')) h (from_time, to_time)
                where p.user_id = ?""", dentist.id());
        return dentist;
    }

    protected long patient(String fullName) {
        return jdbc.queryForObject("""
                insert into patient (full_name, phone, name_search, phone_search) values (?, '01000000101', '', '')
                returning id""", Long.class, fullName);
    }

    protected long service(String nameEn, boolean active) {
        return jdbc.queryForObject("""
                insert into catalog_item (name_ar, name_en, default_price, default_minutes, active)
                values ('حشو', ?, 800, 30, ?) returning id""", Long.class, nameEn, active);
    }

    protected void leavesTheClinic(Person who) {
        jdbc.update("update app_user set active = false where id = ?", who.id());
    }

    protected void acceptsAutomatically(Person dentist) {
        put(dentist, "/api/schedules/me/auto-accept", Map.of("autoAccept", true)).ok();
    }

    // ----- what people do -----

    /** A time on that Monday. */
    protected static String at(String time) {
        return MONDAY + "T" + time;
    }

    protected Answer book(Person who, Person dentist, long patient, String start, int minutes) {
        return post(who, "/api/bookings", Map.of("patientId", patient, "dentistId", dentist.id(), "serviceId", filling,
                "start", start, "minutes", minutes));
    }

    /** Half an hour, booked by the receptionist, so it waits for the dentist's answer. */
    protected long pending(Person dentist, long patient, String start) {
        return book(sara, dentist, patient, start, 30).ok().id();
    }

    /** Half an hour, booked by the dentist, so it needs no answer. */
    protected long confirmed(Person dentist, long patient, String start) {
        return book(dentist, dentist, patient, start, 30).ok().id();
    }

    protected Answer walkIn(Person who, Person dentist, long patient, int minutes) {
        return post(who, "/api/bookings/walk-in", Map.of("patientId", patient, "dentistId", dentist.id(),
                "serviceId", filling, "minutes", minutes));
    }

    /** {@code button}: accept, reject, cancel, arrive, start, complete or no-show. */
    protected Answer press(Person who, String button, long booking) {
        String what = VISIT_STEPS.contains(button) ? "visits" : "bookings";
        return post(who, "/api/" + what + "/" + booking + "/" + button);
    }

    protected Answer move(Person who, long booking, String start, int minutes) {
        return put(who, "/api/bookings/" + booking + "/time", Map.of("start", start, "minutes", minutes));
    }

    protected Answer open(long booking) {
        return get(sara, "/api/bookings/" + booking).ok();
    }

    protected String statusOf(long booking) {
        return open(booking).at("$.status");
    }

    // ----- messages -----

    /** They are written on another thread. An event leaves this table when its message is there. */
    protected void messagesHaveArrived() {
        await().pollDelay(Duration.ZERO).pollInterval(Duration.ofMillis(20)).untilAsserted(() ->
                assertThat(jdbc.queryForList("select event_type from event_publication", String.class)).isEmpty());
    }

    /** What this person finds behind the bell, newest first. */
    protected Answer bellOf(Person who) {
        messagesHaveArrived();
        return get(who, "/api/notifications").ok();
    }
}
