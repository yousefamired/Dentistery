package com.dentistry.scheduling.internal;

import static java.util.stream.Collectors.toMap;

import java.time.LocalDate;
import org.springframework.stereotype.Component;

/** Loads when somebody works. Everything that needs it (calendar, free times, booking) asks here. */
@Component
class WorkingHours {

    private final WeeklyPatternRepository weeks;
    private final ScheduleExceptionRepository exceptions;

    WorkingHours(WeeklyPatternRepository weeks, ScheduleExceptionRepository exceptions) {
        this.weeks = weeks;
        this.exceptions = exceptions;
    }

    /** Right for {@code from} and every later date. */
    Timetable of(long userId, LocalDate from) {
        return new Timetable(
                weeks.findByUserId(userId).stream()
                        .collect(toMap(WeeklyPattern::getEffectiveFrom, WeeklyPattern::toWeek)),
                exceptions.findByUserIdAndDateGreaterThanEqual(userId, from).stream()
                        .collect(toMap(ScheduleException::getDate, ScheduleException::toHours)));
    }
}
