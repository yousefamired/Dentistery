package com.dentistry.scheduling.internal;

import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

/** Working from one time to another on the same day, such as 10:00 to 14:00. */
record TimeRange(@NotNull LocalTime from, @NotNull LocalTime to) {

    TimeRange {
        if (from != null) from = from.truncatedTo(ChronoUnit.MINUTES);
        if (to != null) to = to.truncatedTo(ChronoUnit.MINUTES);
    }

    int fromMinute() {
        return minuteOfDay(from);
    }

    int toMinute() {
        return minuteOfDay(to);
    }

    static int minuteOfDay(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }
}
