package com.dentistry.scheduling.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class TimeRangeTest {

    @Test
    void theClinicPlansInWholeMinutes() {
        assertThat(range("10:00:59", "14:00:01")).isEqualTo(range("10:00", "14:00"));
    }

    @Test
    void minutesAreCountedFromMidnight() {
        TimeRange wholeDay = range("00:00", "23:59");
        assertThat(wholeDay.fromMinute()).isZero();
        assertThat(wholeDay.toMinute()).isEqualTo(24 * 60 - 1);
    }

    /** So that the request is answered with 400 by the validation, and doesn't fail before it. */
    @Test
    void aMissingTimeIsLeftToTheValidation() {
        assertThat(new TimeRange(null, null).from()).isNull();
    }

    private static TimeRange range(String from, String to) {
        return new TimeRange(LocalTime.parse(from), LocalTime.parse(to));
    }
}
