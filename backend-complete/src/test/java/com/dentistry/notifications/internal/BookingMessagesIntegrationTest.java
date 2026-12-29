package com.dentistry.notifications.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.identity.Role;
import com.dentistry.scheduling.BookingApiTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What happens to a booking reaches exactly the people who have to do something about it. */
class BookingMessagesIntegrationTest extends BookingApiTest {

    Person heba;

    @BeforeEach
    void moreReceptionists() {
        heba = person("heba", List.of(Role.RECEPTIONIST, Role.ASSISTANT));
        leavesTheClinic(person("tarek", Role.RECEPTIONIST));
    }

    @Test
    void aBookingThatWaitsIsToldToItsDentist() {
        long id = pending(mona, omar, at("10:00"));
        assertThat(typesFor(mona)).containsExactly("BOOKING_PENDING");
        assertThat(bellOf(mona).<Map<String, String>>at("$[0].params")).isEqualTo(paramsOf(id, "2027-01-04T10:00"));
        assertThat(messages()).isEqualTo(1);
    }

    @Test
    void aBookingThatNeedsNoAnswerIsToldToNobody() {
        confirmed(mona, omar, at("10:00"));
        walkIn(sara, youssef, laila, 30).ok();
        acceptsAutomatically(youssef);
        pending(youssef, omar, at("11:00"));
        messagesHaveArrived();
        assertThat(messages()).isZero();
    }

    @Test
    void theAnswerIsToldToTheReceptionists() {
        long accepted = pending(mona, omar, at("10:00"));
        press(mona, "accept", accepted).ok();
        for (Person who : List.of(sara, heba)) {
            assertThat(typesFor(who)).containsExactly("BOOKING_ACCEPTED");
            assertThat(bellOf(who).<Map<String, String>>at("$[0].params")).isEqualTo(paramsOf(accepted, "2027-01-04T10:00"));
        }

        long rejected = pending(mona, omar, at("11:00"));
        press(mona, "reject", rejected).ok();
        for (Person who : List.of(sara, heba)) {
            assertThat(typesFor(who)).containsExactly("BOOKING_REJECTED", "BOOKING_ACCEPTED");
            assertThat(bellOf(who).<Map<String, String>>at("$[0].params")).isEqualTo(paramsOf(rejected, "2027-01-04T11:00"));
        }

        assertThat(messages()).isEqualTo(2 + 4); // the two questions to Mona, and two answers for two receptionists
    }

    @Test
    void changedHoursAreToldToTheReceptionistsForEveryBookingThatNoLongerFits() {
        long first = confirmed(mona, omar, TUESDAY + "T10:00");
        long second = confirmed(mona, laila, TUESDAY + "T16:00");
        confirmed(mona, laila, at("10:00"));
        String url = "/api/schedules/" + mona.id() + "/exceptions/" + TUESDAY;

        put(mona, url + "?dryRun=true", Map.of("hours", List.of())).ok();
        messagesHaveArrived();
        assertThat(messages()).isZero();

        put(mona, url, Map.of("hours", List.of())).ok();
        for (Person who : List.of(sara, heba)) {
            assertThat(typesFor(who)).containsExactly("NEEDS_RESCHEDULING", "NEEDS_RESCHEDULING");
            assertThat(bellOf(who).<List<String>>at("$[*].params.bookingId"))
                    .containsExactlyInAnyOrder(String.valueOf(first), String.valueOf(second));
        }
        assertThat(bellOf(sara).<List<Map<String, String>>>at("$[*].params")).contains(paramsOf(first, "2027-01-05T10:00"));
        assertThat(messages()).isEqualTo(4);
    }

    @Test
    void cancellingMovingAndTheStepsOfAVisitAreToldToNobody() {
        press(sara, "cancel", confirmed(mona, omar, at("10:00"))).ok();
        long id = confirmed(mona, omar, at("10:00"));
        move(sara, id, at("11:00"), 30).ok();
        for (String step : List.of("arrive", "start", "complete")) press(karim, step, id).ok();
        messagesHaveArrived();
        assertThat(messages()).isZero();
    }

    @Test
    void whatWasRefusedIsToldToNobody() {
        long id = confirmed(mona, omar, at("10:00"));
        press(mona, "accept", id).refused(409, "illegal_move");
        book(sara, mona, laila, at("10:00"), 30).refused(409, "slot_unavailable");
        messagesHaveArrived();
        assertThat(messages()).isZero();
    }

    /** Omar's booking with Mona. */
    private Map<String, String> paramsOf(long booking, String start) {
        return Map.of("bookingId", String.valueOf(booking), "patientId", String.valueOf(omar), "patient", "Omar Hassan",
                "dentist", "Mona", "start", start);
    }

    private List<String> typesFor(Person who) {
        return bellOf(who).at("$[*].type");
    }

    /** For everybody together, so a message to the wrong person is noticed too. */
    private long messages() {
        return jdbc.queryForObject("select count(*) from notification", Long.class);
    }
}
