package com.dentistry.scheduling.internal;

import com.dentistry.shared.web.ApiException;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/** The working hours of one day, in order. None = a day off. Plain Java with no database, so it is easy to test. */
record Hours(List<TimeRange> ranges) {

    static final Hours NONE = new Hours(List.of());
    /** Offered start times are 15 minutes apart. */
    static final int STEP = 15;

    Hours {
        ranges = ranges.stream().sorted(Comparator.comparing(TimeRange::from)).toList();
    }

    /** From a person's input: each period must end after it starts, and none may overlap. */
    static Hours checked(Collection<TimeRange> ranges) {
        var hours = new Hours(List.copyOf(ranges));
        LocalTime last = null;
        for (TimeRange r : hours.ranges) {
            if (!r.from().isBefore(r.to()) || (last != null && r.from().isBefore(last))) {
                throw ApiException.badRequest("invalid_hours", "Periods must end after they start and not overlap");
            }
            last = r.to();
        }
        return hours;
    }

    /** Does all of it fit in one period? Counted in minutes, because a clock that passes midnight starts again at 0. */
    boolean fit(LocalTime start, int minutes) {
        int from = TimeRange.minuteOfDay(start);
        return ranges.stream().anyMatch(r -> r.fromMinute() <= from && from + minutes <= r.toMinute());
    }

    /** Every start time at which this many minutes fit. */
    List<LocalTime> startsFor(int minutes) {
        var starts = new ArrayList<LocalTime>();
        for (TimeRange r : ranges) {
            for (int from = r.fromMinute(); from + minutes <= r.toMinute(); from += STEP) {
                starts.add(LocalTime.of(from / 60, from % 60));
            }
        }
        return starts;
    }
}
