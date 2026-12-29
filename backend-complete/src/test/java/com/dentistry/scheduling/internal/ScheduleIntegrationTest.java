package com.dentistry.scheduling.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.dentistry.Answer;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

/** Normal weeks, single days that are different, and what a change does to bookings. */
class ScheduleIntegrationTest extends HoursApiTest {

    static final List<Map<String, String>> DAY_OFF = List.of();

    Answer schedule(Person whose, String from, String to) {
        return get(receptionist, "/api/schedules/" + whose.id() + "?from=" + from + "&to=" + to);
    }

    Object hoursOn(Person whose, String date) {
        return schedule(whose, date, date).ok().at("$.days[0].hours");
    }

    // ----- reading -----

    @Test
    void withoutHoursEveryDayIsOff() {
        var s = schedule(dentist, MONDAY, "2027-01-17").ok();

        assertThat(s.<Integer>at("$.userId")).isEqualTo((int) dentist.id());
        assertThat(s.<Map<String, ?>>at("$.week")).hasSize(7).allSatisfy((day, hours) -> assertThat(hours).isEqualTo(DAY_OFF));
        assertThat(s.<Object>at("$.next")).isNull();
        assertThat(s.<List<String>>at("$.days[*].date")).hasSize(14).startsWith(MONDAY).endsWith("2027-01-17");
        assertThat(s.<List<Boolean>>at("$.days[*].exception")).containsOnly(false);
    }

    @Test
    void theAskedDaysAreOneToAHundred() {
        assertThat(schedule(dentist, MONDAY, "2027-04-13").ok().<List<?>>at("$.days")).hasSize(100);
        schedule(dentist, MONDAY, "2027-04-14").refused(400, "validation_failed");
        schedule(dentist, TUESDAY, MONDAY).refused(400, "validation_failed");
        schedule(dentist, "someday", MONDAY).refused(400, "validation_failed");
        get(receptionist, "/api/schedules/" + dentist.id() + "?from=" + MONDAY).refused(400, "validation_failed");
    }

    @Test
    void everybodyWhoIsLoggedInReadsAnyHours() {
        var assistant = person("karim", Role.ASSISTANT);
        String days = "?from=" + MONDAY + "&to=" + MONDAY;
        get(assistant, "/api/schedules/" + dentist.id() + days).ok();
        get(assistant, "/api/schedules/99" + days).refused(404, "not_found");
        get(null, "/api/schedules/" + dentist.id() + days).refused(401, "not_authenticated");
    }

    @Test
    void onlyDentistsHaveAutoAccept() {
        assertThat(schedule(dentist, MONDAY, MONDAY).<Boolean>at("$.autoAccept")).isFalse();
        // The page looks for null, so the field must be there.
        assertThat(schedule(receptionist, MONDAY, MONDAY).<Object>at("$.autoAccept")).isNull();

        put(dentist, "/api/schedules/me/auto-accept", Map.of("autoAccept", true)).ok();
        assertThat(schedule(dentist, MONDAY, MONDAY).<Boolean>at("$.autoAccept")).isTrue();
        put(dentist, "/api/schedules/me/auto-accept", Map.of("autoAccept", false)).ok();
        assertThat(schedule(dentist, MONDAY, MONDAY).<Boolean>at("$.autoAccept")).isFalse();

        put(receptionist, "/api/schedules/me/auto-accept", Map.of("autoAccept", true)).refused(403, "forbidden");
        put(dentist, "/api/schedules/me/auto-accept", Map.of()).refused(400, "validation_failed");
    }

    // ----- whose hours somebody may change -----

    void mayChange(Person who, Person whose) {
        changeWeek(who, whose, MONDAY, Map.of(), true).ok();
        changeDay(who, whose, MONDAY, DAY_OFF, true).ok();
        clearDay(who, whose, MONDAY, true).ok();
    }

    void mayNotChange(Person who, Person whose) {
        changeWeek(who, whose, MONDAY, Map.of(), true).refused(403, "forbidden");
        changeDay(who, whose, MONDAY, DAY_OFF, true).refused(403, "forbidden");
        clearDay(who, whose, MONDAY, true).refused(403, "forbidden");
    }

    @Test
    void aDentistChangesOnlyTheirOwnHours() {
        mayChange(dentist, dentist);
        mayNotChange(dentist, person("mona", Role.DENTIST));
        mayNotChange(dentist, receptionist);
    }

    @Test
    void staffDoNotChangeHoursNotEvenTheirOwn() {
        var assistant = person("karim", Role.ASSISTANT);
        for (Person who : List.of(receptionist, assistant)) {
            mayNotChange(who, who);
            mayNotChange(who, dentist);
        }
        mayNotChange(receptionist, assistant);
    }

    @Test
    void withTheRightSomebodyChangesTheShiftsOfStaffButNotOfDentists() {
        var manager = person("nour", Role.RECEPTIONIST, Permission.STAFF_SCHEDULE_MANAGE);
        mayChange(manager, manager);
        mayChange(manager, receptionist);
        mayNotChange(manager, dentist);
        mayNotChange(manager, person("hany", List.of(Role.RECEPTIONIST, Role.DENTIST)));

        var head = person("youssef", Role.DENTIST, Permission.STAFF_SCHEDULE_MANAGE);
        mayChange(head, head);
        mayChange(head, receptionist);
        mayNotChange(head, dentist);
    }

    @Test
    void theAdminChangesAllHours() {
        mayChange(admin, dentist);
        mayChange(admin, receptionist);
        mayChange(admin, admin);
        clearDay(admin, new Person(99, "nobody", "Nobody", null), MONDAY, true).refused(404, "not_found");
    }

    @Test
    void theRightIsCheckedBeforeTheHours() {
        changeDay(receptionist, dentist, MONDAY, hours("14:00-10:00"), true).refused(403, "forbidden");
        changeWeek(receptionist, dentist, MONDAY, Map.of("MONDAY", hours("14:00-10:00")), true).refused(403, "forbidden");
    }

    // ----- the normal week -----

    @Test
    void aNewWeekStartsOnItsDateAndTheOldOneStaysBeforeIt() {
        worksOnMondays(dentist, "10:00-14:00", "16:00-21:00");
        changeWeek(dentist, dentist, NEXT_MONDAY, Map.of("MONDAY", hours("12:00-18:00")), false).ok();

        var now = schedule(dentist, MONDAY, NEXT_MONDAY);
        assertThat(now.<Object>at("$.week.MONDAY")).isEqualTo(hours("10:00-14:00", "16:00-21:00"));
        assertThat(now.<Object>at("$.week.TUESDAY")).isEqualTo(DAY_OFF);
        assertThat(now.<String>at("$.next.effectiveFrom")).isEqualTo(NEXT_MONDAY);
        assertThat(now.<Object>at("$.next.week.MONDAY")).isEqualTo(hours("12:00-18:00"));
        assertThat(now.<Object>at("$.days[0].hours")).isEqualTo(hours("10:00-14:00", "16:00-21:00"));
        assertThat(now.<Object>at("$.days[7].hours")).isEqualTo(hours("12:00-18:00"));

        clock.set(NEXT_MONDAY + "T09:00");
        var later = schedule(dentist, NEXT_MONDAY, NEXT_MONDAY);
        assertThat(later.<Object>at("$.week.MONDAY")).isEqualTo(hours("12:00-18:00"));
        assertThat(later.<Object>at("$.next")).isNull();
        assertThat(hoursOn(dentist, MONDAY)).as("the past").isEqualTo(hours("10:00-14:00", "16:00-21:00"));
    }

    @Test
    void aSecondChangeFromTheSameDateReplacesTheFirst() {
        worksOnMondays(dentist, "10:00-14:00", "16:00-21:00");
        worksOnMondays(dentist, "10:00-15:00");
        assertThat(hoursOn(dentist, MONDAY)).isEqualTo(hours("10:00-15:00"));
        assertThat(jdbc.queryForObject("select count(*) from weekly_pattern", Integer.class)).isEqualTo(1);
    }

    @Test
    void aNewWeekLeavesALaterOneAlone() {
        changeWeek(dentist, dentist, NEXT_MONDAY, Map.of("MONDAY", hours("12:00-18:00")), false).ok();
        worksOnMondays(dentist, "10:00-14:00");
        assertThat(hoursOn(dentist, NEXT_MONDAY)).isEqualTo(hours("12:00-18:00"));
    }

    @Test
    void shiftsOfStaffWorkTheSameWay() {
        var manager = person("nour", Role.DENTIST, Permission.STAFF_SCHEDULE_MANAGE);
        changeWeek(manager, receptionist, MONDAY, Map.of("MONDAY", hours("09:00-17:00")), false).ok();
        changeDay(manager, receptionist, NEXT_MONDAY, hours("09:00-12:00"), false).ok();
        assertThat(hoursOn(receptionist, MONDAY)).isEqualTo(hours("09:00-17:00"));
        assertThat(hoursOn(receptionist, NEXT_MONDAY)).isEqualTo(hours("09:00-12:00"));
        assertThat(hoursOn(dentist, MONDAY)).isEqualTo(DAY_OFF);
    }

    // ----- single days -----

    @Test
    void oneDayIsDifferentAndTheNextWeekIsNormalAgain() {
        worksOnMondays(dentist, "10:00-14:00");
        changeDay(dentist, dentist, MONDAY, hours("16:00-20:00", "10:00-12:00"), false).ok();

        var s = schedule(dentist, MONDAY, NEXT_MONDAY);
        assertThat(s.<Object>at("$.days[0].hours")).isEqualTo(hours("10:00-12:00", "16:00-20:00"));
        assertThat(s.<Boolean>at("$.days[0].exception")).isTrue();
        assertThat(s.<Object>at("$.days[7].hours")).isEqualTo(hours("10:00-14:00"));
        assertThat(s.<Boolean>at("$.days[7].exception")).isFalse();
        assertThat(s.<Object>at("$.week.MONDAY")).isEqualTo(hours("10:00-14:00"));
    }

    @Test
    void aDifferentDayCanBeChangedAgainAndGivenBack() {
        worksOnMondays(dentist, "10:00-14:00");
        changeDay(dentist, dentist, MONDAY, hours("10:00-12:00"), false).ok();
        changeDay(dentist, dentist, MONDAY, hours("10:00-13:00"), false).ok();
        assertThat(hoursOn(dentist, MONDAY)).isEqualTo(hours("10:00-13:00"));

        changeDay(dentist, dentist, MONDAY, DAY_OFF, false).ok();
        var off = schedule(dentist, MONDAY, MONDAY);
        assertThat(off.<Object>at("$.days[0].hours")).isEqualTo(DAY_OFF);
        assertThat(off.<Boolean>at("$.days[0].exception")).isTrue();

        clearDay(dentist, dentist, MONDAY, false).ok();
        var normal = schedule(dentist, MONDAY, MONDAY);
        assertThat(normal.<Object>at("$.days[0].hours")).isEqualTo(hours("10:00-14:00"));
        assertThat(normal.<Boolean>at("$.days[0].exception")).isFalse();
        assertClashes(clearDay(dentist, dentist, MONDAY, false));
    }

    // ----- what is refused -----

    @Test
    void periodsThatOverlapOrEndTooEarlyAreRefused() {
        for (var wrong : List.of(hours("14:00-10:00"), hours("10:00-10:00"), hours("10:00-14:00", "13:00-15:00"))) {
            changeDay(dentist, dentist, MONDAY, wrong, true).refused(400, "invalid_hours");
            changeWeek(dentist, dentist, MONDAY, Map.of("SUNDAY", wrong), true).refused(400, "invalid_hours");
        }
        changeDay(dentist, dentist, MONDAY, hours("10:00-14:00", "14:00-15:00"), true).ok();
    }

    @Test
    void thePastCannotBeChanged() {
        String sunday = "2027-01-03";
        changeWeek(admin, dentist, sunday, Map.of(), true).refused(400, "validation_failed");
        changeDay(admin, dentist, sunday, DAY_OFF, true).refused(400, "validation_failed");
        clearDay(admin, dentist, sunday, true).refused(400, "validation_failed");
    }

    /** At 00:30 in Cairo it is still yesterday in UTC, where the server's own clock runs. */
    @Test
    void todayIsTheClinicsToday() {
        clock.set(TUESDAY + "T00:30");
        changeDay(dentist, dentist, MONDAY, DAY_OFF, true).refused(400, "validation_failed");
        changeDay(dentist, dentist, TUESDAY, DAY_OFF, true).ok();
    }

    @Test
    void valuesThatAreNoHoursAreRefused() {
        String day = "/api/schedules/" + dentist.id() + "/exceptions/" + MONDAY;
        for (String body : List.of("{}", "{\"hours\":null}", "{\"hours\":[null]}", "{\"hours\":[{\"from\":\"10:00\"}]}",
                "{\"hours\":[{\"from\":\"10:00\",\"to\":\"25:00\"}]}", "{\"hours\":[{\"from\":\"\",\"to\":\"12:00\"}]}")) {
            put(dentist, day, body).refused(400, "validation_failed");
        }
        String week = "/api/schedules/" + dentist.id() + "/weekly";
        for (String body : List.of("{}", "{\"effectiveFrom\":\"2027-01-04\"}", "{\"week\":{}}",
                "{\"effectiveFrom\":\"2027-02-30\",\"week\":{}}",
                "{\"effectiveFrom\":\"2027-01-04\",\"week\":{\"FUNDAY\":[]}}",
                "{\"effectiveFrom\":\"2027-01-04\",\"week\":{\"MONDAY\":null}}")) {
            put(dentist, week, body).refused(400, "validation_failed");
        }
        put(dentist, "/api/schedules/" + dentist.id() + "/exceptions/2027-02-30", Map.of("hours", DAY_OFF))
                .refused(400, "validation_failed");
    }

    // ----- bookings that don't fit any more -----

    @Test
    void askingFirstShowsTheClashesAndChangesNothing() {
        worksOnMondays(dentist, "10:00-14:00");
        long early = book(dentist, MONDAY + "T10:00", 30);
        long late = book(dentist, MONDAY + "T13:30", 30);

        var shorter = changeDay(dentist, dentist, MONDAY, hours("10:00-13:45"), true);
        assertClashes(shorter, late);
        assertThat(shorter.<String>at("$.clashes[0].status")).isEqualTo("PENDING");
        assertThat(shorter.<String>at("$.clashes[0].patientName")).isEqualTo("Omar");
        assertThat(shorter.<String>at("$.clashes[0].start")).isEqualTo(MONDAY + "T13:30");
        assertClashes(changeWeek(dentist, dentist, MONDAY, Map.of(), true), early, late);

        assertThat(statusOf(early)).isEqualTo("PENDING");
        assertThat(statusOf(late)).isEqualTo("PENDING");
        assertThat(hoursOn(dentist, MONDAY)).isEqualTo(hours("10:00-14:00"));
    }

    @Test
    void savingMarksTheClashesAndTellsReception() {
        worksOnMondays(dentist, "10:00-14:00");
        long stays = book(dentist, MONDAY + "T10:00", 30);
        long pending = book(dentist, MONDAY + "T13:00", 30);
        long confirmed = book(dentist, MONDAY + "T13:30", 30);
        post(dentist, "/api/bookings/" + confirmed + "/accept").ok();

        var change = changeDay(dentist, dentist, MONDAY, hours("10:00-13:00"), false);

        assertClashes(change, pending, confirmed);
        assertThat(change.<List<String>>at("$.clashes[*].status")).containsOnly("NEEDS_RESCHEDULING");
        assertThat(statusOf(stays)).isEqualTo("PENDING");
        assertThat(statusOf(pending)).isEqualTo("NEEDS_RESCHEDULING");
        assertThat(statusOf(confirmed)).isEqualTo("NEEDS_RESCHEDULING");
        await().untilAsserted(() -> assertThat(get(receptionist, "/api/notifications")
                .<List<String>>at("$[?(@.type == 'NEEDS_RESCHEDULING')].params.bookingId"))
                .containsExactlyInAnyOrder("" + pending, "" + confirmed));
    }

    @Test
    void aNewWeekClashesOnlyFromItsDateOn() {
        worksOnMondays(dentist, "10:00-14:00");
        book(dentist, MONDAY + "T10:00", 30);
        long second = book(dentist, NEXT_MONDAY + "T10:00", 30);
        long third = book(dentist, "2027-01-18T10:00", 30);
        assertClashes(changeWeek(dentist, dentist, NEXT_MONDAY, Map.of("MONDAY", hours("12:00-18:00")), true), second, third);
    }

    @Test
    void aNewWeekDoesNotTouchABookingOnADifferentDay() {
        changeDay(dentist, dentist, MONDAY, hours("16:00-20:00"), false).ok();
        long booking = book(dentist, MONDAY + "T16:00", 30);
        assertClashes(changeWeek(dentist, dentist, MONDAY, Map.of("MONDAY", hours("10:00-14:00")), false));
        assertClashes(clearDay(dentist, dentist, MONDAY, true), booking);
    }

    /** What has begun, is over, or did not fit before is not a clash of this change. */
    @Test
    void onlyWaitingBookingsOfThisDentistThatFittedBeforeCanClash() {
        var colleague = person("mona", Role.DENTIST);
        worksOnMondays(colleague, "09:00-14:00");
        worksOnMondays(dentist, "09:00-14:00");
        long now = book(dentist, MONDAY + "T09:00", 30);
        long arrived = book(dentist, MONDAY + "T10:00", 30);
        post(dentist, "/api/bookings/" + arrived + "/accept").ok();
        post(dentist, "/api/visits/" + arrived + "/arrive").ok();
        long cancelled = book(dentist, MONDAY + "T11:00", 30);
        post(dentist, "/api/bookings/" + cancelled + "/cancel").ok();
        long outside = book(dentist, MONDAY + "T12:00", 30);
        jdbc.update("update booking set start_at = '2027-01-04T20:00' where id = ?", outside);
        long other = book(colleague, MONDAY + "T10:00", 30);
        long clash = book(dentist, MONDAY + "T13:00", 30);

        assertClashes(changeDay(dentist, dentist, MONDAY, DAY_OFF, false), clash);

        assertThat(statusOf(now)).isEqualTo("PENDING");
        assertThat(statusOf(arrived)).isEqualTo("ARRIVED");
        assertThat(statusOf(cancelled)).isEqualTo("CANCELLED");
        assertThat(statusOf(outside)).isEqualTo("PENDING");
        assertThat(statusOf(other)).isEqualTo("PENDING");
    }

    // ----- two people at the same moment -----

    @Test
    void twoPeopleCanChangeTheSameDayAtOnce() {
        for (int day = 1; day <= 5; day++) {
            String date = "2027-02-0" + day;
            changeDay(dentist, dentist, date, DAY_OFF, true).ok(); // both are logged in now
            changeDay(admin, dentist, date, DAY_OFF, true).ok();
            var one = CompletableFuture.supplyAsync(() -> changeDay(dentist, dentist, date, hours("10:00-12:00"), false));
            var two = CompletableFuture.supplyAsync(() -> changeDay(admin, dentist, date, hours("13:00-15:00"), false));
            one.join().ok();
            two.join().ok();
            assertThat(hoursOn(dentist, date)).isIn(hours("10:00-12:00"), hours("13:00-15:00"));
        }
    }

    /** Whoever is first, no booking may be left standing on a day off. */
    @Test
    void aBookingAndADayOffAtTheSameMomentNeverMissEachOther() {
        worksOnMondays(dentist, "10:00-14:00");
        long patient = post(receptionist, "/api/patients", Map.of("fullName", "Omar", "phone", "0100")).ok().id();
        for (int week = 1; week <= 10; week++) {
            String date = LocalDate.parse(MONDAY).plusWeeks(week).toString();
            var booking = CompletableFuture.supplyAsync(() -> post(receptionist, "/api/bookings", Map.of("patientId", patient,
                    "dentistId", dentist.id(), "serviceId", service, "start", date + "T10:00", "minutes", 30)));
            var dayOff = CompletableFuture.supplyAsync(() -> changeDay(admin, dentist, date, DAY_OFF, false));
            dayOff.join().ok();
            if (booking.join().status() == 201) {
                assertThat(statusOf(booking.join().id())).isEqualTo("NEEDS_RESCHEDULING");
            } else {
                booking.join().refused(409, "outside_hours");
            }
        }
    }
}
