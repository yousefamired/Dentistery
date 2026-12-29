package com.dentistry.scheduling.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.scheduling.BookingApiTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** In the tests its timer never rings. They look themselves. */
class BookingWatcherIntegrationTest extends BookingApiTest {

    @Autowired BookingWatcher watcher;

    // ----- running late -----

    @Test
    void aVisitIsLateOneMinuteAfterItsPlannedEnd() {
        long id = inTheChair(at("10:00"));
        long next = confirmed(mona, laila, at("11:00"));

        lookAt("10:30");
        assertThat(typesFor(sara)).isEmpty();

        lookAt("10:31");
        assertThat(typesFor(sara)).containsExactly("RUNNING_LATE");
        assertThat(bellOf(sara).<Map<String, String>>at("$[0].params")).isEqualTo(Map.of(
                "bookingId", String.valueOf(id), "patientId", String.valueOf(omar), "patient", "Omar Hassan",
                "dentist", "Mona", "start", "2027-01-04T10:00", "next", "Laila Ibrahim", "nextStart", "2027-01-04T11:00"));
        for (Person who : List.of(boss, mona, youssef, karim)) assertThat(typesFor(who)).isEmpty();
        assertThat(statusOf(next)).isEqualTo("CONFIRMED");
    }

    @Test
    void aLateVisitIsToldOnce() {
        inTheChair(at("10:00"));
        lookAt("10:31");
        lookAt("10:32");
        lookAt("13:00");
        assertThat(typesFor(sara)).hasSize(1);
    }

    /** Only somebody who is expected or already sits there has to be told. */
    @Test
    void theNextOneIsWhoeverWaitsForThisDentistToday() {
        inTheChair(at("10:00"));
        pending(mona, laila, at("10:30"));
        press(sara, "cancel", confirmed(mona, laila, at("11:00"))).ok();
        confirmed(youssef, laila, at("11:30"));
        confirmed(mona, laila, at("16:00"));
        press(sara, "arrive", confirmed(mona, patient("Nour Khaled"), at("12:30"))).ok();

        lookAt("10:31");

        assertThat(bellOf(sara).<String>at("$[0].params.next")).isEqualTo("Nour Khaled");
        assertThat(bellOf(sara).<String>at("$[0].params.nextStart")).isEqualTo("2027-01-04T12:30");
    }

    @Test
    void perhapsNobodyWaits() {
        inTheChair(at("10:00"));
        confirmed(mona, laila, TUESDAY + "T10:00");
        lookAt("10:31");
        assertThat(bellOf(sara).<String>at("$[0].params.next")).isEmpty();
        assertThat(bellOf(sara).<String>at("$[0].params.nextStart")).isEmpty();
    }

    @Test
    void onlyAVisitInTheChairCanBeLate() {
        press(mona, "complete", inTheChair(at("10:00"))).ok();
        press(sara, "arrive", confirmed(mona, laila, at("11:00"))).ok();
        confirmed(mona, laila, at("12:00"));
        lookAt("13:00");
        assertThat(typesFor(sara)).isEmpty();
    }

    // ----- pending too long -----

    @Test
    void anAnswerIsOverdueTwoHoursBeforeTheStart() {
        long id = pending(mona, omar, at("12:00"));

        lookAt("09:59");
        assertThat(typesFor(sara)).isEmpty();

        lookAt("10:00");
        assertThat(typesFor(sara)).containsExactly("PENDING_TOO_LONG");
        assertThat(bellOf(sara).<Map<String, String>>at("$[0].params")).isEqualTo(Map.of(
                "bookingId", String.valueOf(id), "patientId", String.valueOf(omar), "patient", "Omar Hassan",
                "dentist", "Mona", "start", "2027-01-04T12:00"));
        assertThat(typesFor(mona)).containsExactly("BOOKING_PENDING");
        for (Person who : List.of(boss, youssef, karim)) assertThat(typesFor(who)).isEmpty();
    }

    @Test
    void anOverdueAnswerIsToldOnceForEachTime() {
        long id = pending(mona, omar, at("12:00"));
        lookAt("10:00");
        lookAt("10:01");
        assertThat(typesFor(sara)).hasSize(1);

        move(sara, id, at("16:00"), 30).ok();
        lookAt("13:59");
        assertThat(typesFor(sara)).hasSize(1);
        lookAt("14:00");
        lookAt("14:01");
        assertThat(typesFor(sara)).containsExactly("PENDING_TOO_LONG", "PENDING_TOO_LONG");
    }

    @Test
    void theClinicDecidesWhatIsTooLong() {
        jdbc.update("update clinic_settings set pending_too_long_hours = 1");
        pending(mona, omar, at("12:00"));
        lookAt("10:59");
        assertThat(typesFor(sara)).isEmpty();
        lookAt("11:00");
        assertThat(typesFor(sara)).hasSize(1);
    }

    @Test
    void anAnsweredOrPastBookingIsNotOverdue() {
        press(mona, "accept", pending(mona, omar, at("12:00"))).ok();
        pending(mona, omar, at("10:00"));
        lookAt("10:00"); // the second one starts now
        assertThat(typesFor(sara)).containsExactly("BOOKING_ACCEPTED");
    }

    // ----- helpers -----

    private void lookAt(String time) {
        clock.set(at(time));
        watcher.look();
    }

    /** Omar with Mona, planned for half an hour. */
    private long inTheChair(String start) {
        long id = confirmed(mona, omar, start);
        press(mona, "arrive", id).ok();
        press(mona, "start", id).ok();
        return id;
    }

    private List<String> typesFor(Person who) {
        return bellOf(who).at("$[*].type");
    }
}
