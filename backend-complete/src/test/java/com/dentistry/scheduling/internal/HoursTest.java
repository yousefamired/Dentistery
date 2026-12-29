package com.dentistry.scheduling.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dentistry.shared.web.ApiException;
import java.time.LocalTime;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The hours of one day: what is allowed, what fits, and which start times are offered. */
class HoursTest {

    /** Such as "10:00-14:00 16:00-21:00". */
    static Hours hours(String periods) {
        return Hours.checked(Stream.of(periods.split(" ")).filter(p -> !p.isEmpty()).map(HoursTest::range).toList());
    }

    static TimeRange range(String period) {
        String[] ends = period.split("-");
        return new TimeRange(LocalTime.parse(ends[0]), LocalTime.parse(ends[1]));
    }

    static boolean fits(String hours, String start, int minutes) {
        return hours(hours).fit(LocalTime.parse(start), minutes);
    }

    static List<String> starts(String hours, int minutes) {
        return hours(hours).startsFor(minutes).stream().map(LocalTime::toString).toList();
    }

    @ParameterizedTest
    @ValueSource(strings = {"14:00-10:00", "10:00-10:00", "10:00-14:00 13:59-15:00", "10:00-18:00 12:00-13:00",
            "10:00-14:00 10:00-14:00", "18:00-02:00"})
    void wrongPeriodsAreRefused(String periods) {
        assertThatThrownBy(() -> hours(periods)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getCode()).isEqualTo("invalid_hours"));
    }

    @Test
    void periodsAreSortedAndMayTouch() {
        assertThat(hours("14:00-16:00 10:00-14:00").ranges()).containsExactly(range("10:00-14:00"), range("14:00-16:00"));
    }

    @Test
    void aVisitFitsUpToTheLastMinuteOfAPeriod() {
        assertThat(fits("10:00-14:00", "10:00", 240)).isTrue();
        assertThat(fits("10:00-14:00", "13:30", 30)).isTrue();
        assertThat(fits("10:00-14:00", "13:31", 30)).isFalse();
        assertThat(fits("10:00-14:00", "09:59", 30)).isFalse();
    }

    @Test
    void aVisitNeverRunsThroughABreak() {
        assertThat(fits("10:00-12:00 13:00-15:00", "11:30", 30)).isTrue();
        assertThat(fits("10:00-12:00 13:00-15:00", "11:30", 60)).isFalse();
        assertThat(fits("10:00-12:00 13:00-15:00", "12:15", 15)).isFalse();
    }

    @Test
    void aVisitNeverRunsPastMidnight() {
        assertThat(fits("20:00-23:59", "23:00", 59)).isTrue();
        assertThat(fits("20:00-23:59", "23:30", 60)).isFalse();
        assertThat(starts("22:00-23:59", 60)).containsExactly("22:00", "22:15", "22:30", "22:45");
    }

    @Test
    void nothingFitsOnADayOff() {
        assertThat(Hours.NONE.fit(LocalTime.of(10, 0), 5)).isFalse();
        assertThat(Hours.NONE.startsFor(5)).isEmpty();
    }

    @Test
    void startTimesAreAQuarterApartAndCountFromTheStartOfEachPeriod() {
        assertThat(starts("10:00-11:00 16:10-17:00", 30)).containsExactly("10:00", "10:15", "10:30", "16:10", "16:25");
    }

    @Test
    void aVisitAsLongAsThePeriodHasOneStart() {
        assertThat(starts("10:00-11:00", 60)).containsExactly("10:00");
        assertThat(starts("10:00-11:00", 61)).isEmpty();
    }
}
