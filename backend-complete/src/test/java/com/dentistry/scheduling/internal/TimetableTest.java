package com.dentistry.scheduling.internal;

import static com.dentistry.scheduling.internal.HoursTest.hours;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** "Is somebody working on this date?", from docs/architecture/07-activities.md. */
class TimetableTest {

    static final LocalDate MONDAY = LocalDate.of(2027, 1, 4);
    static final LocalDate NEXT_MONDAY = MONDAY.plusWeeks(1);
    static final Hours MORNING = hours("10:00-14:00");
    static final Hours EVENING = hours("16:00-21:00");

    final Timetable mornings = new Timetable(Map.of(MONDAY, mondays(MORNING)), Map.of());

    static Week mondays(Hours hours) {
        return new Week(Map.of(DayOfWeek.MONDAY, hours));
    }

    @Test
    void theNormalWeekRepeatsFromItsFirstDay() {
        assertThat(mornings.on(MONDAY)).isEqualTo(MORNING);
        assertThat(mornings.on(MONDAY.plusWeeks(50))).isEqualTo(MORNING);
        assertThat(mornings.on(MONDAY.plusDays(1))).isEqualTo(Hours.NONE);
        assertThat(mornings.on(MONDAY.minusWeeks(1))).isEqualTo(Hours.NONE);
    }

    @Test
    void aNewWeekCountsFromItsDateAndNeverBefore() {
        var changed = mornings.withWeek(NEXT_MONDAY, mondays(EVENING));
        assertThat(changed.on(MONDAY)).isEqualTo(MORNING);
        assertThat(changed.on(NEXT_MONDAY)).isEqualTo(EVENING);
        assertThat(mornings.on(NEXT_MONDAY)).as("the original").isEqualTo(MORNING);
    }

    @Test
    void anExceptionWinsOnItsOwnDateOnly() {
        var changed = mornings.withDay(MONDAY, EVENING);
        assertThat(changed.on(MONDAY)).isEqualTo(EVENING);
        assertThat(changed.on(NEXT_MONDAY)).isEqualTo(MORNING);
        assertThat(changed.withoutDay(MONDAY).on(MONDAY)).isEqualTo(MORNING);
    }

    @Test
    void aDayOffIsAnExceptionToo() {
        var changed = mornings.withDay(MONDAY, Hours.NONE);
        assertThat(changed.on(MONDAY)).isEqualTo(Hours.NONE);
        assertThat(changed.hasExceptionOn(MONDAY)).isTrue();
        assertThat(changed.hasExceptionOn(NEXT_MONDAY)).isFalse();
    }

    @Test
    void anExceptionStaysWhenTheNormalWeekChanges() {
        assertThat(mornings.withDay(MONDAY, EVENING).withWeek(MONDAY, Week.EMPTY).on(MONDAY)).isEqualTo(EVENING);
    }

    @Test
    void theNextWeekIsTheFirstOneThatStartsLater() {
        var changed = mornings.withWeek(NEXT_MONDAY, mondays(EVENING)).withWeek(MONDAY.plusWeeks(2), Week.EMPTY);
        assertThat(changed.nextWeekAfter(MONDAY).orElseThrow().getKey()).isEqualTo(NEXT_MONDAY);
        assertThat(changed.nextWeekAfter(MONDAY.plusWeeks(2))).isEmpty();
    }
}
