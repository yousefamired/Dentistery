package com.dentistry.scheduling.internal;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * When one person works, on any date. An exception for that date wins, otherwise the normal week in effect counts.
 *
 * <p>Plain Java with no database. {@code withWeek} and {@code withDay} give a changed copy, so "what would happen
 * if?" is answered without saving anything.
 */
final class Timetable {

    /** Normal weeks by the date they start. */
    private final TreeMap<LocalDate, Week> weeks;
    private final Map<LocalDate, Hours> exceptions;

    Timetable(Map<LocalDate, Week> weeks, Map<LocalDate, Hours> exceptions) {
        this.weeks = new TreeMap<>(weeks);
        this.exceptions = Map.copyOf(exceptions);
    }

    Hours on(LocalDate date) {
        Hours exception = exceptions.get(date);
        return exception != null ? exception : weekOn(date).on(date.getDayOfWeek());
    }

    Week weekOn(LocalDate date) {
        var entry = weeks.floorEntry(date); // the newest one that has started
        return entry == null ? Week.EMPTY : entry.getValue();
    }

    boolean hasExceptionOn(LocalDate date) {
        return exceptions.containsKey(date);
    }

    /** The next normal week that starts after this date. */
    Optional<Map.Entry<LocalDate, Week>> nextWeekAfter(LocalDate date) {
        return Optional.ofNullable(weeks.higherEntry(date));
    }

    Timetable withWeek(LocalDate effectiveFrom, Week week) {
        var changed = new TreeMap<>(weeks);
        changed.put(effectiveFrom, week);
        return new Timetable(changed, exceptions);
    }

    Timetable withDay(LocalDate date, Hours hours) {
        var changed = new HashMap<>(exceptions);
        changed.put(date, hours);
        return new Timetable(weeks, changed);
    }

    Timetable withoutDay(LocalDate date) {
        var changed = new HashMap<>(exceptions);
        changed.remove(date);
        return new Timetable(weeks, changed);
    }
}
