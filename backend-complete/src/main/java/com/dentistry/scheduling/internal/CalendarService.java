package com.dentistry.scheduling.internal;

import com.dentistry.identity.Role;
import com.dentistry.identity.StaffMember;
import com.dentistry.identity.UserDirectory;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.DateSpan;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Puts hours and bookings together, and works out the free times. */
@Service
@Transactional(readOnly = true)
class CalendarService {

    private final BookingRepository bookings;
    private final WorkingHours workingHours;
    private final UserDirectory users;
    private final BookingRights rights;
    private final BookingResponses responses;
    private final ClinicClock clock;

    CalendarService(BookingRepository bookings, WorkingHours workingHours, UserDirectory users, BookingRights rights,
                    BookingResponses responses, ClinicClock clock) {
        this.bookings = bookings;
        this.workingHours = workingHours;
        this.users = users;
        this.rights = rights;
        this.responses = responses;
        this.clock = clock;
    }

    /** @param dentistId null = all dentists */
    CalendarResponse calendar(DateSpan span, Long dentistId) {
        var days = new ArrayList<CalendarResponse.Day>();
        for (StaffMember dentist : users.activeWithRole(Role.DENTIST)) {
            if (dentistId != null && dentist.id() != dentistId) continue;
            Timetable timetable = workingHours.of(dentist.id(), span.from());
            for (LocalDate date : span.days()) {
                days.add(new CalendarResponse.Day(date, dentist.id(), timetable.on(date).ranges()));
            }
        }
        var planned = bookings.findPlanned(span.from().atStartOfDay(), span.to().plusDays(1).atStartOfDay(), dentistId);
        return new CalendarResponse(days, responses.of(planned));
    }

    /**
     * Start times at which this many minutes fit, such as 10:00 and 10:15.
     *
     * @param except the booking that is being moved: its own time counts as free. Null = none
     */
    List<LocalTime> freeTimes(long dentistId, LocalDate date, int minutes, Long except) {
        rights.requireBookingsOf(dentistId);
        DateSpan.of(date, date, 1); // refuses a year like 999999
        LocalDateTime now = clock.now();
        List<Booking> taken = bookings.findHoldingDentist(dentistId, date.atStartOfDay(),
                date.plusDays(1).atStartOfDay(), except);
        return workingHours.of(dentistId, date).on(date).startsFor(minutes).stream()
                .filter(time -> {
                    LocalDateTime start = date.atTime(time);
                    LocalDateTime end = start.plusMinutes(minutes);
                    return !start.isBefore(now) && taken.stream()
                            .noneMatch(b -> b.getHeldFrom().isBefore(end) && start.isBefore(b.getHeldUntil()));
                })
                .toList();
    }
}
