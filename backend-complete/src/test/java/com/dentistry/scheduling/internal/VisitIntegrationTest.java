package com.dentistry.scheduling.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.scheduling.BookingApiTest;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The clinic is 2 hours ahead of UTC in January, so 10:00 is 08:00Z in the two real times. */
class VisitIntegrationTest extends BookingApiTest {

    @Test
    void aVisitGoesFromTheWaitingRoomToTheEnd() {
        long id = confirmed(mona, omar, at("10:00"));
        clock.set(at("09:50"));
        assertThat(press(karim, "arrive", id).ok().<String>at("$.status")).isEqualTo("ARRIVED");

        clock.set(at("10:05"));
        Answer started = press(karim, "start", id).ok();
        assertThat(started.<String>at("$.status")).isEqualTo("IN_TREATMENT");
        assertThat(started.<String>at("$.actualStart")).isEqualTo("2027-01-04T08:05:00Z");
        assertThat(started.<String>at("$.actualEnd")).isNull();

        clock.set(at("10:20"));
        Answer finished = press(karim, "complete", id).ok();
        assertThat(finished.<String>at("$.status")).isEqualTo("COMPLETED");
        assertThat(finished.<String>at("$.actualStart")).isEqualTo("2027-01-04T08:05:00Z");
        assertThat(finished.<String>at("$.actualEnd")).isEqualTo("2027-01-04T08:20:00Z");
        assertThat(finished.<String>at("$.start")).isEqualTo("2027-01-04T10:00"); // the plan stays in the history
        assertThat(finished.<Integer>at("$.minutes")).isEqualTo(30);
    }

    @Test
    void everybodyWhoWorksHereMovesAVisitAlong() {
        for (Person who : List.of(boss, mona, youssef, sara, karim)) {
            long id = confirmed(mona, omar, at("10:00"));
            for (String step : List.of("arrive", "start", "complete")) press(who, step, id).ok();
            jdbc.update("delete from booking");
        }
        long id = confirmed(mona, omar, at("10:00"));
        for (String step : List.of("arrive", "start", "complete", "no-show")) {
            press(null, step, id).refused(401, "not_authenticated");
        }
        get(null, "/api/visits/unfinished").refused(401, "not_authenticated");
    }

    @Test
    void nobodyArrivesBeforeTheDayOfTheVisit() {
        long id = confirmed(mona, omar, TUESDAY + "T19:00");
        clock.set(at("23:59"));
        press(sara, "arrive", id).refused(409, "too_early");
        clock.set(TUESDAY + "T00:00");
        press(sara, "arrive", id).ok();
    }

    @Test
    void nobodyIsMissingBeforeTheStart() {
        long id = confirmed(mona, omar, at("10:00"));
        clock.set(at("09:59"));
        press(sara, "no-show", id).refused(409, "too_early");
        clock.set(at("10:00"));
        assertThat(press(sara, "no-show", id).ok().<String>at("$.status")).isEqualTo("NO_SHOW");
    }

    @Test
    void aDentistTreatsOnePatientAtATime() {
        long first = confirmed(mona, omar, at("10:00"));
        long second = confirmed(mona, laila, at("10:30"));
        long elsewhere = confirmed(youssef, laila, at("12:00"));
        for (long id : List.of(first, second, elsewhere)) press(sara, "arrive", id).ok();
        press(mona, "start", first).ok();

        press(mona, "start", second).refused(409, "dentist_busy");
        press(youssef, "start", elsewhere).ok();

        press(mona, "complete", first).ok();
        press(mona, "start", second).ok();
    }

    // ----- walk-in -----

    /** Outside the hours of the dentist on purpose: the patient is already here. */
    @Test
    void aWalkInIsInTheWaitingRoomAtOnce() {
        clock.set(at("09:07:40"));
        Answer visit = walkIn(sara, mona, omar, 20);

        assertThat(visit.status()).isEqualTo(201);
        assertThat(visit.<String>at("$.status")).isEqualTo("ARRIVED");
        assertThat(visit.<String>at("$.start")).isEqualTo("2027-01-04T09:07");
        assertThat(visit.<Integer>at("$.minutes")).isEqualTo(20);
        assertThat(visit.<String>at("$.actualStart")).isNull();
        press(karim, "start", visit.id()).ok();
    }

    @Test
    void aWalkInNeedsAFreeDentistAndAFreePatient() {
        pending(mona, laila, at("10:00"));
        clock.set(at("09:45"));
        walkIn(sara, mona, omar, 30).refused(409, "slot_unavailable");
        walkIn(sara, youssef, laila, 30).refused(409, "patient_busy");
        walkIn(sara, mona, omar, 15).ok();
    }

    @Test
    void aWalkInFollowsTheRulesForWhoCanBeBooked() {
        walkIn(sara, karim, omar, 30).refused(400, "validation_failed");
        walkIn(sara, mona, 999, 30).refused(404, "not_found");
        walkIn(sara, mona, omar, 4).refused(400, "validation_failed");
        walkIn(mona, mona, omar, 30).ok();
    }

    // ----- real time and planned time -----

    @Test
    void finishingEarlyFreesTheRestOfTheTime() {
        long id = book(mona, mona, omar, at("10:00"), 120).ok().id();
        clock.set(at("10:00"));
        press(mona, "arrive", id).ok();
        press(mona, "start", id).ok();
        clock.set(at("10:30"));
        book(sara, mona, laila, at("10:30"), 30).refused(409, "slot_unavailable");

        press(mona, "complete", id).ok();

        book(sara, mona, laila, at("10:30"), 30).ok();
        book(sara, youssef, omar, at("10:30"), 30).ok();
    }

    @Test
    void aVisitNobodyFinishedStaysInSight() {
        long id = startedAt("19:30", "19:30");
        assertThat(unfinished()).isEmpty();

        clock.set(TUESDAY + "T00:00");
        assertThat(unfinished()).containsExactly((int) id);

        press(sara, "complete", id).ok();
        assertThat(unfinished()).isEmpty();
    }

    @Test
    void aForgottenVisitEndsWhenItWasPlannedToEnd() {
        long id = startedAt("19:30", "19:35");
        clock.set(TUESDAY + "T09:00");
        assertThat(press(sara, "complete", id).ok().<String>at("$.actualEnd")).isEqualTo("2027-01-04T18:00:00Z");
    }

    @Test
    void aForgottenVisitNeverEndsBeforeItStarted() {
        long id = startedAt("19:30", "20:10");
        clock.set(TUESDAY + "T09:00");
        assertThat(press(sara, "complete", id).ok().<String>at("$.actualEnd")).isEqualTo("2027-01-04T18:10:00Z");
    }

    /** Late on the same day is not forgotten: that is the real end. */
    @Test
    void aVisitThatTookLongerKeepsItsRealEnd() {
        long id = startedAt("19:30", "19:30");
        clock.set(at("23:59"));
        assertThat(press(sara, "complete", id).ok().<String>at("$.actualEnd")).isEqualTo("2027-01-04T21:59:00Z");
    }

    /** Planned for half an hour. */
    private long startedAt(String planned, String real) {
        long id = confirmed(mona, omar, at(planned));
        clock.set(at(real));
        press(mona, "arrive", id).ok();
        press(mona, "start", id).ok();
        return id;
    }

    private List<Integer> unfinished() {
        return get(karim, "/api/visits/unfinished").ok().at("$[*].id");
    }
}
