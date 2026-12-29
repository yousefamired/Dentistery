package com.dentistry.inventory.internal;

import static com.dentistry.inventory.internal.InstrumentStatus.AVAILABLE;
import static com.dentistry.inventory.internal.InstrumentStatus.BROKEN;
import static com.dentistry.inventory.internal.InstrumentStatus.IN_STERILIZATION;
import static com.dentistry.inventory.internal.InstrumentStatus.RETIRED;
import static java.util.Collections.nCopies;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.dentistry.Answer;
import com.dentistry.ApiTest;
import com.dentistry.AtTheSameTime;
import com.dentistry.identity.Role;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InstrumentIntegrationTest extends ApiTest {

    /** The arrows of docs/architecture/05-states.md, 5.3. */
    static final Map<InstrumentStatus, Set<InstrumentStatus>> ARROWS = Map.of(
            AVAILABLE, Set.of(IN_STERILIZATION, BROKEN, RETIRED),
            IN_STERILIZATION, Set.of(AVAILABLE, BROKEN),
            BROKEN, Set.of(AVAILABLE, RETIRED),
            RETIRED, Set.of());

    Person assistant;
    Person dentist;

    @BeforeEach
    void setUp() {
        assistant = person("karim", Role.ASSISTANT);
        dentist = person("mona", Role.DENTIST);
    }

    /** Messages are written on another thread. None of them may arrive in the middle of the next test. */
    @AfterEach
    void waitForMessages() {
        await().until(() -> jdbc.queryForObject("select count(*) from event_publication", Integer.class) == 0);
    }

    @Test
    void dentistsAssistantsAndTheAdminManageInstruments() {
        for (Person who : List.of(assistant, dentist, person("boss", Role.ADMIN))) {
            long drill = post(who, "/api/instruments", Map.of("name", "Drill")).ok().id();
            move(who, drill, "IN_STERILIZATION").ok();
            get(who, "/api/instruments").ok();
            get(who, "/api/instruments/" + drill + "/changes").ok();
        }
    }

    @Test
    void aReceptionistHasNothingToDoWithInstruments() {
        long drill = add("Drill");
        Person receptionist = person("sara", Role.RECEPTIONIST);
        everyRequest(receptionist, drill).forEach(answer -> answer.refused(403, "forbidden"));
        everyRequest(null, drill).forEach(answer -> answer.refused(401, "not_authenticated"));
        assertThat(history(drill)).containsExactly("AVAILABLE");
    }

    @Test
    void aNewInstrumentIsAvailable() {
        var added = post(assistant, "/api/instruments", Map.of("name", " Drill ")).ok();
        assertThat(added.status()).isEqualTo(201);
        assertThat(added.<String>at("$.name")).isEqualTo("Drill");
        assertThat(added.<String>at("$.status")).isEqualTo("AVAILABLE");
        assertThat(added.<String>at("$.changedByName")).isEqualTo("Karim");
        assertThat(added.<String>at("$.changedAt")).isEqualTo("2027-01-04T07:00:00Z");
    }

    @Test
    void onlyTheMovesOfTheDiagramAreAllowed() {
        for (InstrumentStatus from : InstrumentStatus.values()) {
            for (InstrumentStatus to : InstrumentStatus.values()) {
                long drill = add("Drill");
                jdbc.update("update instrument set status = ? where id = ?", from.name(), drill);
                Answer answer = move(assistant, drill, to.name());
                if (ARROWS.get(from).contains(to)) {
                    assertThat(answer.ok().<String>at("$.status")).isEqualTo(to.name());
                    assertThat(history(drill)).containsExactly(to.name(), "AVAILABLE");
                } else {
                    answer.refused(409, "illegal_move");
                    assertThat(history(drill)).as(from + " to " + to).containsExactly("AVAILABLE");
                }
            }
        }
    }

    @Test
    void everyChangeIsKeptWithWhoAndWhen() {
        long drill = add("Drill");
        clock.forward(Duration.ofMinutes(30));
        move(dentist, drill, "IN_STERILIZATION").ok();
        clock.forward(Duration.ofMinutes(30));
        move(assistant, drill, "AVAILABLE").ok();

        assertThat(history(drill)).containsExactly("AVAILABLE", "IN_STERILIZATION", "AVAILABLE");
        var changes = get(assistant, "/api/instruments/" + drill + "/changes");
        assertThat(changes.<List<String>>at("$[*].byName")).containsExactly("Karim", "Mona", "Karim");
        assertThat(changes.<List<String>>at("$[*].at"))
                .containsExactly("2027-01-04T08:00:00Z", "2027-01-04T07:30:00Z", "2027-01-04T07:00:00Z");
        var inTheList = get(assistant, "/api/instruments");
        assertThat(inTheList.<String>at("$[0].changedByName")).isEqualTo("Karim");
        assertThat(inTheList.<String>at("$[0].changedAt")).isEqualTo("2027-01-04T08:00:00Z");
    }

    @Test
    void aBrokenInstrumentIsToldToTheTreatmentRoom() {
        Person receptionist = person("sara", Role.RECEPTIONIST);
        long drill = add("Drill");
        move(assistant, drill, "IN_STERILIZATION").ok();
        assertThat(brokenMessages(dentist)).isEmpty();

        move(assistant, drill, "BROKEN").ok();
        move(assistant, drill, "RETIRED").ok();
        assertThat(brokenMessages(dentist)).containsExactly(Map.of("item", "Drill"));
        assertThat(brokenMessages(assistant)).hasSize(1);
        assertThat(brokenMessages(receptionist)).isEmpty();
    }

    @Test
    void whenTwoPeopleReportTheSameBrokenDrillItCountsOnce() {
        long drill = add("Drill");
        var answers = AtTheSameTime.send(nCopies(2, () -> move(assistant, drill, "BROKEN")));

        assertThat(answers).extracting(Answer::status).containsExactlyInAnyOrder(200, 409);
        assertThat(history(drill)).containsExactly("BROKEN", "AVAILABLE");
        assertThat(brokenMessages(dentist)).hasSize(1);
    }

    @Test
    void impossibleValuesAreRefused() {
        long drill = add("Drill");
        post(assistant, "/api/instruments", Map.of("name", " ")).refused(400, "validation_failed");
        post(assistant, "/api/instruments", Map.of("name", "D".repeat(121))).refused(400, "validation_failed");
        move(assistant, drill, "LOST").refused(400, "validation_failed");
        put(assistant, "/api/instruments/" + drill + "/status", Map.of()).refused(400, "validation_failed");
        move(assistant, 99, "BROKEN").refused(404, "not_found");
    }

    // ----- helpers -----

    private long add(String name) {
        return post(assistant, "/api/instruments", Map.of("name", name)).ok().id();
    }

    private Answer move(Person who, long id, String status) {
        return put(who, "/api/instruments/" + id + "/status", Map.of("status", status));
    }

    private List<Answer> everyRequest(Person who, long id) {
        return List.of(get(who, "/api/instruments"), post(who, "/api/instruments", Map.of("name", "Drill")),
                move(who, id, "BROKEN"), get(who, "/api/instruments/" + id + "/changes"));
    }

    /** Newest first. */
    private List<String> history(long id) {
        return get(assistant, "/api/instruments/" + id + "/changes").ok().at("$[*].status");
    }

    private List<Map<String, String>> brokenMessages(Person who) {
        waitForMessages();
        return get(who, "/api/notifications").ok().at("$[?(@.type == 'INSTRUMENT_BROKEN')].params");
    }
}
