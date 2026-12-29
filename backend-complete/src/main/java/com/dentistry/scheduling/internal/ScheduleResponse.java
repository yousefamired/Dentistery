package com.dentistry.scheduling.internal;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * @param week       the normal week on the first day asked for
 * @param next       a new normal week that starts later, or null
 * @param autoAccept null for people who are not dentists
 */
record ScheduleResponse(long userId, Map<DayOfWeek, List<TimeRange>> week, Next next, List<Day> days,
                        Boolean autoAccept) {

    record Next(LocalDate effectiveFrom, Map<DayOfWeek, List<TimeRange>> week) {}

    record Day(LocalDate date, List<TimeRange> hours, boolean exception) {}
}
