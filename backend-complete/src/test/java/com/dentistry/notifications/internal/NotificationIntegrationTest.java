package com.dentistry.notifications.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.identity.Role;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The bell itself. Who gets which message is in BookingMessagesIntegrationTest and InventoryMessagesIntegrationTest. */
class NotificationIntegrationTest extends ApiTest {

    Person sara;
    Person heba;

    @BeforeEach
    void setUp() {
        sara = person("sara", Role.RECEPTIONIST);
        heba = person("heba", Role.RECEPTIONIST);
    }

    @Test
    void theNewestMessageComesFirst() {
        long first = message(sara, "Gloves");
        long second = message(sara, "Masks");

        Answer bell = get(sara, "/api/notifications").ok();

        assertThat(ids(sara)).containsExactly(second, first);
        assertThat(bell.<String>at("$[0].type")).isEqualTo("INSTRUMENT_BROKEN");
        assertThat(bell.<Map<String, String>>at("$[0].params")).isEqualTo(Map.of("item", "Masks"));
        assertThat(bell.<String>at("$[0].createdAt")).isEqualTo("2027-01-04T07:00:00Z");
        assertThat(bell.<String>at("$[0].readAt")).isNull();
    }

    @Test
    void theListStopsAfterAHundredButTheBellCountsAll() {
        for (int i = 1; i <= 101; i++) message(sara, "Gloves");
        assertThat(ids(sara)).hasSize(100).contains(101L).doesNotContain(1L);
        assertThat(unread(sara)).isEqualTo(101);
    }

    @Test
    void everybodySeesOnlyTheirOwn() {
        long own = message(sara, "Gloves");
        long other = message(heba, "Masks");

        assertThat(ids(sara)).containsExactly(own);
        assertThat(unread(sara)).isEqualTo(1);
        post(sara, "/api/notifications/" + other + "/read").refused(404, "not_found");
        assertThat(unread(heba)).isEqualTo(1);
    }

    @Test
    void aMessageIsReadOnce() {
        long id = message(sara, "Gloves");
        message(sara, "Masks");
        clock.forward(Duration.ofMinutes(1));

        assertThat(post(sara, "/api/notifications/" + id + "/read").status()).isEqualTo(204);
        clock.forward(Duration.ofMinutes(1));
        post(sara, "/api/notifications/" + id + "/read").ok();

        assertThat(readAt(sara, id)).isEqualTo("2027-01-04T07:01:00Z");
        assertThat(unread(sara)).isEqualTo(1);
        post(sara, "/api/notifications/999/read").refused(404, "not_found");
    }

    @Test
    void readAllLeavesWhatThePersonHasNotSeen() {
        long old = message(sara, "Gloves");
        post(sara, "/api/notifications/" + old + "/read").ok();
        clock.forward(Duration.ofMinutes(1));
        long seen = message(sara, "Masks");
        long ofSomebodyElse = message(heba, "Masks");
        long newestSeen = message(sara, "Needles");
        long later = message(sara, "Cotton");

        assertThat(post(sara, "/api/notifications/read-all", Map.of("upTo", newestSeen)).status()).isEqualTo(204);

        assertThat(readAt(sara, old)).isEqualTo("2027-01-04T07:00:00Z");
        assertThat(readAt(sara, seen)).isEqualTo("2027-01-04T07:01:00Z");
        assertThat(readAt(sara, newestSeen)).isEqualTo("2027-01-04T07:01:00Z");
        assertThat(readAt(sara, later)).isNull();
        assertThat(readAt(heba, ofSomebodyElse)).isNull();
        assertThat(unread(sara)).isEqualTo(1);
    }

    @Test
    void readAllMustSayUpToWhere() {
        message(sara, "Gloves");
        post(sara, "/api/notifications/read-all", Map.of()).refused(400, "validation_failed");
        assertThat(unread(sara)).isEqualTo(1);
    }

    @Test
    void theBellNeedsALogin() {
        get(null, "/api/notifications").refused(401, "not_authenticated");
        get(null, "/api/notifications/unread-count").refused(401, "not_authenticated");
        post(null, "/api/notifications/1/read").refused(401, "not_authenticated");
        post(null, "/api/notifications/read-all", Map.of("upTo", 1)).refused(401, "not_authenticated");
    }

    private long message(Person to, String item) {
        return jdbc.queryForObject("""
                insert into notification (user_id, type, params, created_at)
                values (?, 'INSTRUMENT_BROKEN', jsonb_build_object('item', ?::text), '2027-01-04T07:00Z') returning id""",
                Long.class, to.id(), item);
    }

    private List<Long> ids(Person who) {
        return get(who, "/api/notifications").ok().<List<Integer>>at("$[*].id").stream().map(Integer::longValue).toList();
    }

    private int unread(Person who) {
        return get(who, "/api/notifications/unread-count").ok().at("$.count");
    }

    private String readAt(Person who, long id) {
        return get(who, "/api/notifications").ok().<List<String>>at("$[?(@.id == " + id + ")].readAt").getFirst();
    }
}
