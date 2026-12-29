package com.dentistry.scheduling.internal;

import static com.dentistry.scheduling.BookingStatus.ARRIVED;
import static com.dentistry.scheduling.BookingStatus.CONFIRMED;
import static com.dentistry.scheduling.BookingStatus.IN_TREATMENT;
import static com.dentistry.scheduling.BookingStatus.NEEDS_RESCHEDULING;
import static com.dentistry.scheduling.BookingStatus.PENDING;
import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.identity.Role;
import com.dentistry.scheduling.BookingApiTest;
import com.dentistry.scheduling.BookingStatus;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class BookingIntegrationTest extends BookingApiTest {

    // ----- booking -----

    @Test
    void aReceptionistsBookingWaitsForTheDentist() {
        Answer made = book(sara, mona, omar, at("10:00"), 45);

        assertThat(made.status()).isEqualTo(201);
        Map<String, Object> expected = new HashMap<>(Map.of("id", (int) made.id(), "patientId", (int) omar,
                "patientName", "Omar Hassan", "patientPhone", "01000000101", "dentistId", (int) mona.id(),
                "dentistName", "Mona", "serviceId", (int) filling, "service", Map.of("nameAr", "حشو", "nameEn", "Filling"),
                "start", "2027-01-04T10:00", "minutes", 45));
        expected.putAll(Map.of("status", "PENDING", "lateCancellation", false, "createdByName", "Sara"));
        expected.put("actualStart", null);
        expected.put("actualEnd", null);
        assertThat(made.<Map<String, Object>>at("$")).isEqualTo(expected);
        assertThat(open(made.id()).<Map<String, Object>>at("$")).isEqualTo(expected);
    }

    @Test
    void aBookingNeedsNoAnswerWhenTheDentistMadeItOrAcceptsAutomatically() {
        assertThat(book(mona, mona, omar, at("10:00"), 30).<String>at("$.status")).isEqualTo("CONFIRMED");

        acceptsAutomatically(mona);

        assertThat(book(sara, mona, omar, at("11:00"), 30).<String>at("$.status")).isEqualTo("CONFIRMED");
        assertThat(book(sara, youssef, omar, at("12:00"), 30).<String>at("$.status")).isEqualTo("PENDING");
    }

    @Test
    void anAdminBooksForEveryDentistButDoesNotAnswerForThemByDoingSo() {
        assertThat(book(boss, mona, omar, at("10:00"), 30).ok().<String>at("$.status")).isEqualTo("PENDING");
    }

    @Test
    void dentistsBookOnlyForThemselvesAndAssistantsNotAtAll() {
        book(youssef, mona, omar, at("10:00"), 30).refused(403, "forbidden");
        book(karim, mona, omar, at("10:00"), 30).refused(403, "forbidden");
        book(null, mona, omar, at("10:00"), 30).refused(401, "not_authenticated");
        walkIn(youssef, mona, omar, 30).refused(403, "forbidden");
        walkIn(karim, mona, omar, 30).refused(403, "forbidden");
        walkIn(null, mona, omar, 30).refused(401, "not_authenticated");
    }

    /** The doctor who owns the clinic is an admin and a dentist. */
    @Test
    void severalRolesAddUp() {
        jdbc.update("insert into user_role values (?, 'ADMIN')", mona.id());
        assertThat(book(mona, mona, omar, at("10:00"), 30).ok().<String>at("$.status")).isEqualTo("CONFIRMED");
        long forYoussef = book(mona, youssef, laila, at("10:00"), 30).ok().id();
        assertThat(statusOf(forYoussef)).isEqualTo("PENDING");
        press(mona, "accept", forYoussef).ok();

        jdbc.update("insert into user_role values (?, 'RECEPTIONIST')", youssef.id());
        long forMona = book(youssef, mona, omar, at("11:00"), 30).ok().id();
        assertThat(waiting(youssef)).containsExactly(forMona);
        press(youssef, "accept", forMona).refused(403, "forbidden");
    }

    @Test
    void onlyAnActiveDentistAndAnActiveServiceCanBeBooked() {
        long oldService = service("Full denture", false);
        bookWith("serviceId", oldService).refused(400, "validation_failed");
        bookWith("dentistId", sara.id()).refused(400, "validation_failed");
        bookWith("serviceId", 999).refused(404, "not_found");
        bookWith("dentistId", 999).refused(404, "not_found");
        bookWith("patientId", 999).refused(404, "not_found");

        leavesTheClinic(mona);
        bookWith("minutes", 30).refused(400, "validation_failed");
    }

    @Test
    void aBookingTakesFiveMinutesToEightHours() {
        for (Object minutes : new Object[] {4, 0, -30, 481, "long"}) {
            bookWith("minutes", minutes).refused(400, "validation_failed");
        }
        bookWith("minutes", 5).ok();
        walkIn(sara, youssef, laila, 481).refused(400, "validation_failed");
        walkIn(sara, youssef, laila, 480).ok();
    }

    @Test
    void halfAMinuteIsRefusedAndNotCutOff() {
        bookWith("minutes", 30.5).refused(400, "validation_failed");
    }

    /**
     * On this night the clocks in Cairo jump from 00:00 to 01:00. The clinic wrote down 00:30, so that is what it must
     * read back, also when the server's own computer lives in Cairo.
     */
    @Test
    void aTimeIsSavedExactlyAsItWasTyped() {
        put(boss, "/api/schedules/" + mona.id() + "/exceptions/2027-04-30?dryRun=false",
                Map.of("hours", List.of(Map.of("from", "00:00", "to", "23:59")))).ok();
        var timeZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Cairo"));
        try {
            long booking = book(sara, mona, omar, "2027-04-30T00:30", 30).ok().id();
            assertThat(open(booking).<String>at("$.start")).startsWith("2027-04-30T00:30");
        } finally {
            TimeZone.setDefault(timeZone);
        }
    }

    @Test
    void nothingMayBeMissing() {
        for (String field : List.of("patientId", "dentistId", "serviceId", "start", "minutes")) {
            bookWith(field, null).refused(400, "validation_failed");
        }
        bookWith("start", "tomorrow").refused(400, "validation_failed");
    }

    @Test
    void aBookingFitsInsideOnePeriodOfTheDay() {
        book(sara, mona, omar, at("09:45"), 30).refused(409, "outside_hours");
        book(sara, mona, omar, at("13:31"), 30).refused(409, "outside_hours");
        book(sara, mona, omar, at("13:30"), 180).refused(409, "outside_hours"); // over the break
        book(sara, mona, omar, at("15:00"), 30).refused(409, "outside_hours");
        book(sara, mona, omar, "2027-01-06T10:00", 30).refused(409, "outside_hours"); // Wednesday
        book(sara, mona, omar, at("10:00"), 240).ok(); // exactly the whole morning
        book(sara, mona, omar, at("19:30"), 30).ok();
    }

    @Test
    void aTimeThatHasPassedCannotBeBooked() {
        clock.set(at("10:05"));
        book(sara, mona, omar, at("10:04"), 30).refused(400, "time_passed");
        book(sara, mona, omar, "2026-12-28T10:00", 30).refused(400, "time_passed");
        book(sara, mona, omar, at("10:05"), 30).ok();
    }

    @Test
    void bookingsOfOneDentistMayTouchButNotOverlap() {
        pending(mona, omar, at("11:00"));

        book(sara, mona, laila, at("11:00"), 30).refused(409, "slot_unavailable");
        book(sara, mona, laila, at("10:45"), 30).refused(409, "slot_unavailable");
        book(sara, mona, laila, at("11:29"), 30).refused(409, "slot_unavailable");
        book(sara, mona, laila, at("11:10"), 10).refused(409, "slot_unavailable");
        book(sara, mona, laila, at("10:30"), 90).refused(409, "slot_unavailable");
        book(sara, mona, laila, at("10:30"), 30).ok();
        book(sara, mona, laila, at("11:30"), 30).ok();
        book(sara, youssef, laila, at("11:00"), 30).ok();
    }

    @Test
    void onePatientCannotBeWithTwoDentistsAtTheSameTime() {
        pending(mona, omar, at("11:00"));
        book(sara, youssef, omar, at("11:15"), 30).refused(409, "patient_busy");
        book(sara, youssef, omar, at("11:30"), 30).ok();
    }

    @Test
    void aBookingThatIsOffFreesItsTimeAtOnce() {
        press(mona, "reject", pending(mona, omar, at("10:00"))).ok();
        press(sara, "cancel", pending(mona, omar, at("10:00"))).ok();
        long missed = confirmed(mona, omar, at("10:00"));
        clock.set(at("10:00"));
        press(sara, "no-show", missed).ok();
        pending(mona, omar, at("10:00"));
    }

    // ----- the answer -----

    @Test
    void theDentistAcceptsOrRejects() {
        assertThat(press(mona, "accept", pending(mona, omar, at("10:00"))).ok().<String>at("$.status")).isEqualTo("CONFIRMED");
        assertThat(press(mona, "reject", pending(mona, omar, at("11:00"))).ok().<String>at("$.status")).isEqualTo("REJECTED");
    }

    @Test
    void onlyThatDentistOrAnAdminAnswers() {
        for (String answer : List.of("accept", "reject")) {
            long id = pending(mona, omar, at("10:00"));
            press(youssef, answer, id).refused(403, "forbidden");
            press(sara, answer, id).refused(403, "forbidden");
            press(karim, answer, id).refused(403, "forbidden");
            press(null, answer, id).refused(401, "not_authenticated");
            assertThat(statusOf(id)).isEqualTo("PENDING");
            press(boss, answer, id).ok();
            jdbc.update("delete from booking");
        }
    }

    // ----- another time -----

    @Test
    void movingKeepsWhatWasAgreed() {
        long waiting = pending(mona, omar, at("10:00"));
        Answer moved = move(sara, waiting, TUESDAY + "T16:00", 60).ok();
        assertThat(moved.<String>at("$.start")).isEqualTo("2027-01-05T16:00");
        assertThat(moved.<Integer>at("$.minutes")).isEqualTo(60);
        assertThat(moved.<String>at("$.status")).isEqualTo("PENDING");

        long agreed = confirmed(mona, omar, at("10:00"));
        assertThat(move(sara, agreed, at("11:00"), 30).ok().<String>at("$.status")).isEqualTo("CONFIRMED");
    }

    @Test
    void aBookingThatNeedsANewTimeIsConfirmedWhenItGetsOne() {
        long id = pending(mona, omar, at("10:00"));
        takesTheDayOff(mona, MONDAY);
        assertThat(statusOf(id)).isEqualTo("NEEDS_RESCHEDULING");

        assertThat(move(sara, id, TUESDAY + "T10:00", 30).ok().<String>at("$.status")).isEqualTo("CONFIRMED");
        book(sara, mona, laila, TUESDAY + "T10:00", 30).refused(409, "slot_unavailable");
    }

    @Test
    void aBookingMayOverlapItsOwnOldTime() {
        long id = pending(mona, omar, at("10:00"));
        move(sara, id, at("10:15"), 30).ok();
        move(sara, id, at("10:15"), 60).ok();
        book(sara, mona, laila, at("10:00"), 15).ok();
    }

    @Test
    void aBookingCannotMoveToATakenTime() {
        pending(mona, laila, at("11:00"));
        pending(youssef, omar, at("12:00"));
        long id = pending(mona, omar, at("10:00"));

        move(sara, id, at("11:15"), 30).refused(409, "slot_unavailable");
        move(sara, id, at("12:15"), 30).refused(409, "patient_busy");
        assertThat(open(id).<String>at("$.start")).isEqualTo("2027-01-04T10:00");
    }

    @Test
    void aMoveFollowsTheSameRulesAsABooking() {
        long id = pending(mona, omar, at("10:00"));
        move(sara, id, at("14:00"), 30).refused(409, "outside_hours");
        move(sara, id, at("08:59"), 30).refused(400, "time_passed");
        move(sara, id, at("11:00"), 4).refused(400, "validation_failed");
        move(sara, id, at("11:00"), 481).refused(400, "validation_failed");
        put(sara, "/api/bookings/" + id + "/time", Map.of("minutes", 30)).refused(400, "validation_failed");
        put(sara, "/api/bookings/" + id + "/time", Map.of("start", at("11:00"))).refused(400, "validation_failed");
    }

    // ----- cancelling -----

    @Test
    void receptionistsAndTheOwnDentistMoveAndCancel() {
        for (Person who : List.of(sara, mona, boss)) {
            long id = pending(mona, omar, at("10:00"));
            move(who, id, at("11:00"), 30).ok();
            assertThat(press(who, "cancel", id).ok().<String>at("$.status")).isEqualTo("CANCELLED");
        }
        long id = pending(mona, omar, at("10:00"));
        for (Person who : List.of(youssef, karim)) {
            move(who, id, at("11:00"), 30).refused(403, "forbidden");
            press(who, "cancel", id).refused(403, "forbidden");
        }
        press(null, "cancel", id).refused(401, "not_authenticated");
    }

    @Test
    void aCancellationIsLateLessThanTwoHoursBeforeTheStart() {
        long inTime = confirmed(mona, omar, at("12:00"));
        long late = confirmed(youssef, laila, at("12:00"));
        clock.set(at("10:00"));
        assertThat(cancelledLate(inTime)).isFalse();
        clock.set(at("10:01"));
        assertThat(cancelledLate(late)).isTrue();
    }

    @Test
    void theClinicDecidesWhatIsLate() {
        jdbc.update("update clinic_settings set late_cancellation_hours = 1");
        long id = confirmed(mona, omar, at("12:00"));
        clock.set(at("11:00"));
        assertThat(cancelledLate(id)).isFalse();
    }

    @Test
    void onlyAnAgreedTimeCanBeCancelledLate() {
        long unanswered = pending(mona, omar, at("11:00"));
        long offered = confirmed(youssef, laila, at("11:00"));
        takesTheDayOff(youssef, MONDAY);
        clock.set(at("10:59"));
        assertThat(cancelledLate(unanswered)).isFalse();
        assertThat(cancelledLate(offered)).isFalse();
    }

    // ----- lists -----

    @Test
    void waitingShowsWhatNeedsAnAnswerOrANewTime() {
        long second = pending(mona, omar, TUESDAY + "T10:00");
        long first = pending(youssef, omar, at("10:00"));
        long needsNewTime = confirmed(youssef, laila, at("12:00"));
        confirmed(mona, laila, at("16:00"));
        press(youssef, "reject", pending(youssef, laila, at("17:00"))).ok();
        takesTheDayOff(youssef, MONDAY);

        assertThat(waiting(sara)).containsExactly(first, needsNewTime, second);
        assertThat(waiting(boss)).containsExactly(first, needsNewTime, second);
        assertThat(waiting(mona)).containsExactly(second);
        assertThat(waiting(karim)).isEmpty();
        get(null, "/api/bookings/waiting").refused(401, "not_authenticated");

        clock.set("2027-02-01T09:00");
        assertThat(waiting(sara)).containsExactly(first, needsNewTime, second); // nobody has solved them yet
    }

    @Test
    void anUnknownBookingIsNotFound() {
        get(sara, "/api/bookings/999").refused(404, "not_found");
        move(sara, 999, at("10:00"), 30).refused(404, "not_found");
        for (String button : List.of("accept", "reject", "cancel", "arrive", "start", "complete", "no-show")) {
            press(boss, button, 999).refused(404, "not_found");
        }
    }

    // ----- which move is possible from where: docs/architecture/05-states.md -----

    static final Map<String, Set<BookingStatus>> POSSIBLE_FROM = Map.of(
            "accept", Set.of(PENDING),
            "reject", Set.of(PENDING),
            "cancel", Set.of(PENDING, CONFIRMED, NEEDS_RESCHEDULING),
            "move", Set.of(PENDING, CONFIRMED, NEEDS_RESCHEDULING),
            "arrive", Set.of(CONFIRMED),
            "no-show", Set.of(CONFIRMED),
            "start", Set.of(ARRIVED),
            "complete", Set.of(IN_TREATMENT));

    @ParameterizedTest
    @EnumSource
    void onlyTheMovesOfTheDiagramArePossible(BookingStatus status) {
        POSSIBLE_FROM.forEach((button, from) -> {
            long id = bookingThatIs(status);
            Answer answer = button.equals("move") ? move(boss, id, TUESDAY + "T10:00", 30) : press(boss, button, id);
            if (from.contains(status)) {
                answer.ok();
            } else {
                answer.refused(409, "illegal_move");
                assertThat(statusOf(id)).isEqualTo(status.name());
            }
            jdbc.update("delete from booking");
        });
    }

    /** Planned for this moment, so no move is refused because of the time. */
    private long bookingThatIs(BookingStatus status) {
        return jdbc.queryForObject("""
                insert into booking (patient_id, dentist_user_id, catalog_item_id, start_at, planned_minutes, status,
                                     actual_start, created_by, created_at)
                values (?, ?, ?, '2027-01-04T09:00', 30, ?, '2027-01-04T07:00Z', ?, now()) returning id""",
                Long.class, omar, mona.id(), filling, status.name(), sara.id());
    }

    // ----- helpers -----

    /** A good request with one other value. Null = the field is missing. */
    private Answer bookWith(String field, Object value) {
        var request = new HashMap<String, Object>(Map.of("patientId", omar, "dentistId", mona.id(), "serviceId", filling,
                "start", at("10:00"), "minutes", 30));
        if (value == null) request.remove(field);
        else request.put(field, value);
        return post(sara, "/api/bookings", request);
    }

    private void takesTheDayOff(Person dentist, String date) {
        put(dentist, "/api/schedules/" + dentist.id() + "/exceptions/" + date, Map.of("hours", List.of())).ok();
    }

    private boolean cancelledLate(long id) {
        return press(sara, "cancel", id).ok().at("$.lateCancellation");
    }

    private List<Long> waiting(Person who) {
        return get(who, "/api/bookings/waiting").ok().<List<Integer>>at("$[*].id").stream().map(Integer::longValue).toList();
    }
}
