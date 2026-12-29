package com.dentistry.scheduling.internal;

import com.dentistry.scheduling.BookingStatus;
import com.dentistry.scheduling.PendingTooLong;
import com.dentistry.scheduling.RunningLate;
import com.dentistry.settings.ClinicClock;
import com.dentistry.settings.ClinicSettingsProvider;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Looks every minute for two things nobody clicks on: a visit that takes longer than planned, and a booking that
 * still has no answer shortly before it starts. Each booking is marked, so it warns once.
 */
@Component
class BookingWatcher {

    private static final List<BookingStatus> WAITING = List.of(BookingStatus.CONFIRMED, BookingStatus.ARRIVED);

    private final BookingRepository bookings;
    private final ClinicSettingsProvider settings;
    private final ClinicClock clock;
    private final ApplicationEventPublisher events;

    BookingWatcher(BookingRepository bookings, ClinicSettingsProvider settings, ClinicClock clock,
                   ApplicationEventPublisher events) {
        this.bookings = bookings;
        this.settings = settings;
        this.clock = clock;
        this.events = events;
    }

    @Scheduled(initialDelayString = "${dentistry.booking-watcher.first-look}",
            fixedDelayString = "${dentistry.booking-watcher.every}")
    @Transactional
    public void look() {
        LocalDateTime now = clock.now();
        // This one first: nextAfter() below loads bookings without a lock, and Hibernate would use those old copies here.
        LocalDateTime soon = now.plusHours(settings.current().pendingTooLongHours());
        for (Booking pending : bookings.findPendingTooLong(now, soon)) {
            pending.markPendingWarned(clock.instant());
            events.publishEvent(new PendingTooLong(pending.toInfo()));
        }
        for (Booking late : bookings.findRunningLate(now)) {
            late.markLateWarned(clock.instant());
            var next = nextAfter(late);
            events.publishEvent(next == null
                    ? new RunningLate(late.toInfo(), null, null)
                    : new RunningLate(late.toInfo(), next.getPatientId(), next.getStartAt()));
        }
    }

    /** Who comes next to this dentist on the same day, or null. */
    private Booking nextAfter(Booking late) {
        var endOfDay = late.getStartAt().toLocalDate().plusDays(1).atStartOfDay();
        return bookings.findPlanned(late.getStartAt(), endOfDay, late.getDentistId()).stream()
                .filter(b -> b.getStartAt().isAfter(late.getStartAt()) && WAITING.contains(b.getStatus()))
                .findFirst().orElse(null);
    }
}
