package com.dentistry.scheduling.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.Answer;
import com.dentistry.identity.Role;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** What the calendar shows, and the free times that are offered. */
class CalendarIntegrationTest extends HoursApiTest {

    static final String SUNDAY = "2027-01-10";

    Answer calendar(String from, String to) {
        return get(receptionist, "/api/calendar?from=" + from + "&to=" + to);
    }

    Answer askFree(Person who, String date, int minutes) {
        return get(who, "/api/free-times?dentistId=" + dentist.id() + "&date=" + date + "&minutes=" + minutes);
    }

    List<String> freeTimes(String date, int minutes) {
        return askFree(receptionist, date, minutes).ok().at("$");
    }

    void leaves(Person who) {
        jdbc.update("update app_user set active = false where id = ?", who.id());
    }

    // ----- the calendar -----

    @Test
    void everyActiveDentistHasEveryDay() {
        var mona = person("mona", Role.DENTIST);
        var gone = person("gone", Role.DENTIST);
        worksOnMondays(dentist, "10:00-14:00", "16:00-21:00");
        worksOnMondays(gone, "10:00-14:00");
        leaves(gone);
        changeDay(admin, dentist, TUESDAY, hours("12:00-13:00"), false).ok();

        var c = calendar(MONDAY, SUNDAY).ok();

        assertThat(c.<List<?>>at("$.days")).hasSize(2 * 7);
        assertThat(ids(c, "$.days[*].dentistId")).containsOnly(dentist.id(), mona.id());
        String ofAhmed = "$.days[?(@.dentistId == " + dentist.id() + ")]";
        assertThat(c.<List<String>>at(ofAhmed + ".date")).hasSize(7).startsWith(MONDAY, TUESDAY).endsWith(SUNDAY);
        assertThat(c.<List<Object>>at(ofAhmed + ".hours")).startsWith(
                hours("10:00-14:00", "16:00-21:00"), hours("12:00-13:00"), hours());
        assertThat(c.<List<?>>at("$.bookings")).isEmpty();
    }

    @Test
    void oneDentistCanBeAskedForAlone() {
        var mona = person("mona", Role.DENTIST);
        worksOnMondays(dentist, "10:00-14:00");
        worksOnMondays(mona, "10:00-14:00");
        book(dentist, MONDAY + "T10:00", 30);
        long hers = book(mona, MONDAY + "T10:00", 30);

        var c = get(receptionist, "/api/calendar?from=" + MONDAY + "&to=" + MONDAY + "&dentistId=" + mona.id()).ok();

        assertThat(ids(c, "$.days[*].dentistId")).containsExactly(mona.id());
        assertThat(ids(c, "$.bookings[*].id")).containsExactly(hers);
    }

    @Test
    void bookingsOfTheFirstAndTheLastDayAreInItByTime() {
        for (String date : List.of(MONDAY, TUESDAY, SUNDAY, NEXT_MONDAY)) {
            changeDay(admin, dentist, date, hours("00:00-23:59"), false).ok();
        }
        long last = book(dentist, SUNDAY + "T23:29", 30);
        long first = book(dentist, TUESDAY + "T00:00", 30);
        long middle = book(dentist, TUESDAY + "T10:00", 30);
        book(dentist, MONDAY + "T23:29", 30);
        book(dentist, NEXT_MONDAY + "T00:00", 30);

        assertThat(ids(calendar(TUESDAY, SUNDAY).ok(), "$.bookings[*].id")).containsExactly(first, middle, last);
    }

    /** The screen decides what to draw. The day's counts need the cancelled ones too. */
    @Test
    void cancelledBookingsAndThoseOfADentistWhoLeftAreStillInIt() {
        worksOnMondays(dentist, "10:00-14:00");
        long cancelled = book(dentist, MONDAY + "T10:00", 30);
        post(receptionist, "/api/bookings/" + cancelled + "/cancel").ok();
        long waiting = book(dentist, MONDAY + "T11:00", 30);
        leaves(dentist);

        var c = calendar(MONDAY, MONDAY).ok();

        assertThat(c.<List<?>>at("$.days")).isEmpty();
        assertThat(ids(c, "$.bookings[*].id")).containsExactly(cancelled, waiting);
        assertThat(c.<List<String>>at("$.bookings[*].status")).containsExactly("CANCELLED", "PENDING");
    }

    @Test
    void aBookingSaysWhoWhatAndWhen() {
        worksOnMondays(dentist, "10:00-14:00");
        book(dentist, MONDAY + "T10:30", 45);

        Map<String, ?> b = calendar(MONDAY, MONDAY).ok().at("$.bookings[0]");

        assertThat(b).containsOnlyKeys("id", "patientId", "patientName", "patientPhone", "dentistId", "dentistName",
                "serviceId", "service", "start", "minutes", "status", "actualStart", "actualEnd", "lateCancellation",
                "createdByName");
        assertThat(b.get("patientName")).isEqualTo("Omar");
        assertThat(b.get("patientPhone")).isEqualTo("0100");
        assertThat(b.get("dentistName")).isEqualTo("Ahmed");
        assertThat(b.get("service")).isEqualTo(Map.of("nameAr", "كشف", "nameEn", "Check-up"));
        assertThat(b.get("start")).isEqualTo(MONDAY + "T10:30");
        assertThat(b.get("minutes")).isEqualTo(45);
        assertThat(b.get("actualStart")).isNull();
        assertThat(b.get("lateCancellation")).isEqualTo(false);
        assertThat(b.get("createdByName")).isEqualTo("Sara");
    }

    @Test
    void theCalendarShowsOneToAHundredDaysToEverybodyWhoIsLoggedIn() {
        assertThat(calendar(MONDAY, "2027-04-13").ok().<List<?>>at("$.days")).hasSize(100);
        calendar(MONDAY, "2027-04-14").refused(400, "validation_failed");
        calendar(TUESDAY, MONDAY).refused(400, "validation_failed");
        get(receptionist, "/api/calendar?from=" + MONDAY).refused(400, "validation_failed");
        get(person("karim", Role.ASSISTANT), "/api/calendar?from=" + MONDAY + "&to=" + MONDAY).ok();
        get(null, "/api/calendar?from=" + MONDAY + "&to=" + MONDAY).refused(401, "not_authenticated");
    }

    // ----- free times -----

    @Test
    void aVisitIsOfferedEveryQuarterWhereItFitsBeforeAndAfterTheBreak() {
        worksOnMondays(dentist, "10:00-11:00", "16:00-17:00");
        assertThat(freeTimes(MONDAY, 30)).containsExactly("10:00", "10:15", "10:30", "16:00", "16:15", "16:30");
        assertThat(freeTimes(MONDAY, 60)).containsExactly("10:00", "16:00");
        assertThat(freeTimes(MONDAY, 65)).isEmpty();
        assertThat(freeTimes(MONDAY, 5)).startsWith("10:00").endsWith("16:45").hasSize(8);
    }

    @Test
    void aDayOffHasNoFreeTimesAndAnExtraDayHasThem() {
        worksOnMondays(dentist, "10:00-11:00");
        assertThat(freeTimes(TUESDAY, 60)).isEmpty();
        changeDay(dentist, dentist, TUESDAY, hours("18:00-19:00"), false).ok();
        changeDay(dentist, dentist, NEXT_MONDAY, hours(), false).ok();
        assertThat(freeTimes(TUESDAY, 60)).containsExactly("18:00");
        assertThat(freeTimes(NEXT_MONDAY, 60)).isEmpty();
    }

    @Test
    void timesOfTodayThatHavePassedAreNotOffered() {
        worksOnMondays(dentist, "10:00-11:00");
        clock.set(MONDAY + "T10:15");
        assertThat(freeTimes(MONDAY, 15)).containsExactly("10:15", "10:30", "10:45");
        clock.set(MONDAY + "T10:16");
        assertThat(freeTimes(MONDAY, 15)).containsExactly("10:30", "10:45");
        clock.set(TUESDAY + "T00:30");
        assertThat(freeTimes(MONDAY, 15)).isEmpty();
    }

    @Test
    void takenTimesAreNotOfferedAndTheirEdgesAre() {
        worksOnMondays(dentist, "10:00-12:00");
        book(dentist, MONDAY + "T10:30", 30);
        assertThat(freeTimes(MONDAY, 30)).containsExactly("10:00", "11:00", "11:15", "11:30");
        assertThat(freeTimes(MONDAY, 45)).containsExactly("11:00", "11:15");
    }

    @Test
    void aBookingThatIsMovedDoesNotStandInItsOwnWay() {
        worksOnMondays(dentist, "10:00-11:00");
        long moved = book(dentist, MONDAY + "T10:00", 30);
        book(dentist, MONDAY + "T10:45", 15);
        String url = "/api/free-times?dentistId=" + dentist.id() + "&date=" + MONDAY + "&minutes=30&except=" + moved;
        assertThat(get(receptionist, url).ok().<List<String>>at("$")).containsExactly("10:00", "10:15");
        assertThat(freeTimes(MONDAY, 30)).isEmpty();
    }

    @Test
    void onlyBookingsThatHoldTheirTimeTakeIt() {
        worksOnMondays(dentist, "10:00-10:30");
        long first = book(dentist, MONDAY + "T10:00", 30);
        assertThat(freeTimes(MONDAY, 30)).as("pending").isEmpty();
        post(dentist, "/api/bookings/" + first + "/reject").ok();
        assertThat(freeTimes(MONDAY, 30)).as("rejected").containsExactly("10:00");

        long second = book(dentist, MONDAY + "T10:00", 30);
        post(dentist, "/api/bookings/" + second + "/accept").ok();
        assertThat(freeTimes(MONDAY, 30)).as("confirmed").isEmpty();
        post(receptionist, "/api/bookings/" + second + "/cancel").ok();
        assertThat(freeTimes(MONDAY, 30)).as("cancelled").containsExactly("10:00");
    }

    @Test
    void aVisitThatFinishedEarlyGivesTheRestOfItsTimeBack() {
        worksOnMondays(dentist, "09:00-10:00");
        long visit = book(dentist, MONDAY + "T09:00", 60);
        post(dentist, "/api/bookings/" + visit + "/accept").ok();
        for (String step : List.of("arrive", "start")) post(dentist, "/api/visits/" + visit + "/" + step).ok();
        clock.set(MONDAY + "T09:20");
        assertThat(freeTimes(MONDAY, 15)).isEmpty();
        post(dentist, "/api/visits/" + visit + "/complete").ok();
        assertThat(freeTimes(MONDAY, 15)).containsExactly("09:30", "09:45");
    }

    @Test
    void everyOfferedTimeCanReallyBeBooked() {
        worksOnMondays(dentist, "10:00-11:30", "13:10-14:00");
        book(dentist, MONDAY + "T10:20", 20);
        clock.set(MONDAY + "T09:50");
        List<String> offered = freeTimes(MONDAY, 20);
        assertThat(offered).containsExactly("10:00", "10:45", "11:00", "13:10", "13:25", "13:40");
        for (String time : offered) {
            long booking = book(dentist, MONDAY + "T" + time, 20);
            post(receptionist, "/api/bookings/" + booking + "/cancel").ok();
        }
    }

    @Test
    void aDentistSeesOnlyTheirOwnFreeTimesAndAnAssistantNone() {
        askFree(dentist, MONDAY, 30).ok();
        askFree(admin, MONDAY, 30).ok();
        askFree(person("hany", List.of(Role.DENTIST, Role.RECEPTIONIST)), MONDAY, 30).ok();
        askFree(person("mona", Role.DENTIST), MONDAY, 30).refused(403, "forbidden");
        askFree(person("karim", Role.ASSISTANT), MONDAY, 30).refused(403, "forbidden");
        askFree(null, MONDAY, 30).refused(401, "not_authenticated");
    }

    @Test
    void aVisitTakesFiveMinutesToEightHours() {
        worksOnMondays(dentist, "10:00-18:00");
        assertThat(freeTimes(MONDAY, 480)).containsExactly("10:00");
        askFree(receptionist, MONDAY, 4).refused(400, "validation_failed");
        askFree(receptionist, MONDAY, 481).refused(400, "validation_failed");
        askFree(receptionist, "2027-02-30", 30).refused(400, "validation_failed");
        get(receptionist, "/api/free-times?dentistId=" + dentist.id() + "&date=" + MONDAY).refused(400, "validation_failed");
    }

    /** Their bookings can still be moved, for example until a colleague takes over. New ones are refused. */
    @Test
    void aDentistWhoLeftCannotBeBookedButOldBookingsCanBeMoved() {
        worksOnMondays(dentist, "10:00-11:00");
        long booking = book(dentist, MONDAY + "T10:00", 30);
        leaves(dentist);

        assertThat(freeTimes(MONDAY, 30)).containsExactly("10:30");
        put(receptionist, "/api/bookings/" + booking + "/time", Map.of("start", MONDAY + "T10:30", "minutes", 30)).ok();
        long patient = get(receptionist, "/api/bookings/" + booking).number("$.patientId").longValue();
        post(receptionist, "/api/bookings", Map.of("patientId", patient, "dentistId", dentist.id(), "serviceId", service,
                "start", NEXT_MONDAY + "T10:00", "minutes", 30)).refused(400, "validation_failed");
    }
}
