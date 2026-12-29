package com.dentistry.scheduling.internal;

import com.dentistry.identity.Role;
import com.dentistry.identity.UserDirectory;
import com.dentistry.scheduling.NeedsRescheduling;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.DateSpan;
import com.dentistry.shared.web.ApiException;
import java.time.LocalDate;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Changes working hours. Every change can be asked twice: with dryRun it saves nothing and only tells which bookings
 * would not fit any more. Without it, the hours are saved and those bookings are marked, in one transaction.
 */
@Service
class ScheduleService {

    private final WeeklyPatternRepository weeks;
    private final ScheduleExceptionRepository exceptions;
    private final DentistPreferencesRepository preferences;
    private final BookingRepository bookings;
    private final WorkingHours workingHours;
    private final UserDirectory users;
    private final BookingRights rights;
    private final BookingResponses responses;
    private final ClinicClock clock;
    private final ApplicationEventPublisher events;

    ScheduleService(WeeklyPatternRepository weeks, ScheduleExceptionRepository exceptions,
                    DentistPreferencesRepository preferences, BookingRepository bookings, WorkingHours workingHours,
                    UserDirectory users, BookingRights rights, BookingResponses responses, ClinicClock clock,
                    ApplicationEventPublisher events) {
        this.weeks = weeks;
        this.exceptions = exceptions;
        this.preferences = preferences;
        this.bookings = bookings;
        this.workingHours = workingHours;
        this.users = users;
        this.rights = rights;
        this.responses = responses;
        this.clock = clock;
        this.events = events;
    }

    @Transactional(readOnly = true)
    ScheduleResponse hours(long userId, DateSpan span) {
        var person = users.get(userId);
        Timetable timetable = workingHours.of(userId, span.from());
        var days = span.days().stream()
                .map(d -> new ScheduleResponse.Day(d, timetable.on(d).ranges(), timetable.hasExceptionOn(d))).toList();
        var next = timetable.nextWeekAfter(span.from())
                .map(e -> new ScheduleResponse.Next(e.getKey(), e.getValue().toResponse())).orElse(null);
        return new ScheduleResponse(userId, timetable.weekOn(span.from()).toResponse(), next, days,
                person.hasRole(Role.DENTIST) ? preferences.isAutoAccept(userId) : null);
    }

    /** A new normal week from a date on. The old one stays, so earlier dates keep showing what was true then. */
    @Transactional
    HoursChangeResponse changeWeek(long userId, WeekRequest req, boolean dryRun) {
        LocalDate from = req.effectiveFrom();
        Timetable before = lock(userId, from);
        Week week = Week.checked(req.week());
        if (!dryRun) {
            var pattern = weeks.findByUserIdAndEffectiveFrom(userId, from).orElseGet(() -> new WeeklyPattern(userId, from));
            pattern.change(week);
            weeks.save(pattern);
        }
        return clashes(userId, before, before.withWeek(from, week), dryRun);
    }

    /** Other hours on one date. None = a day off. */
    @Transactional
    HoursChangeResponse changeDay(long userId, LocalDate date, DayRequest req, boolean dryRun) {
        Timetable before = lock(userId, date);
        Hours hours = Hours.checked(req.hours());
        if (!dryRun) {
            var day = exceptions.findByUserIdAndDate(userId, date).orElseGet(() -> new ScheduleException(userId, date));
            day.change(hours);
            exceptions.save(day);
        }
        return clashes(userId, before, before.withDay(date, hours), dryRun);
    }

    /** Back to the normal week on that date. */
    @Transactional
    HoursChangeResponse clearDay(long userId, LocalDate date, boolean dryRun) {
        Timetable before = lock(userId, date);
        if (!dryRun) exceptions.findByUserIdAndDate(userId, date).ifPresent(exceptions::delete);
        return clashes(userId, before, before.withoutDay(date), dryRun);
    }

    @Transactional
    void setAutoAccept(boolean autoAccept) {
        preferences.save(new DentistPreferences(rights.me().id(), autoAccept));
    }

    /** Checks the right and the date, and keeps bookings out until the change is done. */
    private Timetable lock(long userId, LocalDate changedFrom) {
        rights.requireHoursOf(userId);
        if (changedFrom.isBefore(clock.today())) throw ApiException.invalid("The past can't be changed");
        bookings.lockDentist(userId);
        return workingHours.of(userId, clock.today());
    }

    /** Bookings that fitted before and don't fit now. One that was already outside the hours is not this change's fault. */
    private HoursChangeResponse clashes(long userId, Timetable before, Timetable after, boolean dryRun) {
        List<Booking> clashes = bookings.findUpcoming(userId, clock.now()).stream()
                .filter(b -> fits(before, b) && !fits(after, b)).toList();
        if (!dryRun) {
            for (Booking b : clashes) {
                b.needNewTime();
                events.publishEvent(new NeedsRescheduling(b.toInfo()));
            }
        }
        return new HoursChangeResponse(responses.of(clashes));
    }

    private static boolean fits(Timetable timetable, Booking b) {
        return timetable.on(b.getStartAt().toLocalDate()).fit(b.getStartAt().toLocalTime(), b.getPlannedMinutes());
    }
}
