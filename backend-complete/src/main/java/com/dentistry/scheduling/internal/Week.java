package com.dentistry.scheduling.internal;

import java.time.DayOfWeek;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** A normal week. Every weekday is in it; a day off has no periods. */
record Week(Map<DayOfWeek, Hours> days) {

    static final Week EMPTY = new Week(Map.of());

    Week {
        var all = new EnumMap<DayOfWeek, Hours>(DayOfWeek.class);
        for (DayOfWeek day : DayOfWeek.values()) all.put(day, days.getOrDefault(day, Hours.NONE));
        days = all;
    }

    static Week checked(Map<DayOfWeek, List<TimeRange>> input) {
        var days = new EnumMap<DayOfWeek, Hours>(DayOfWeek.class);
        input.forEach((day, ranges) -> days.put(day, Hours.checked(ranges)));
        return new Week(days);
    }

    Hours on(DayOfWeek day) {
        return days.get(day);
    }

    /** As the screen wants it: {"MONDAY": [{"from": "10:00", "to": "14:00"}], ...}. */
    Map<DayOfWeek, List<TimeRange>> toResponse() {
        var result = new EnumMap<DayOfWeek, List<TimeRange>>(DayOfWeek.class);
        days.forEach((day, hours) -> result.put(day, hours.ranges()));
        return result;
    }
}
