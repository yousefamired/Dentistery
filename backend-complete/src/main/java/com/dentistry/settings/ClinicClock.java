package com.dentistry.settings;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/**
 * What time it is in the clinic. The server may run anywhere (in Docker it uses UTC), so "today" and "in 2 hours"
 * must come from here and never from {@code LocalDate.now()}.
 *
 * <p>Two kinds of time are used on purpose: an {@link Instant} for what really happened (a payment, the start of a
 * treatment), and a local date and time for what is planned (a booking at 10:00 stays at 10:00 when the clocks change).
 */
@Component
public class ClinicClock {

    private final Clock clock;
    private final ClinicSettingsProvider settings;

    public ClinicClock(Clock clock, ClinicSettingsProvider settings) {
        this.clock = clock;
        this.settings = settings;
    }

    /** This moment, for "when did it happen". The database keeps microseconds, so finer parts are dropped here. */
    public Instant instant() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    /** The clinic's date and time, to the minute. */
    public LocalDateTime now() {
        return localTime(instant());
    }

    public LocalDate today() {
        return now().toLocalDate();
    }

    public YearMonth thisMonth() {
        return YearMonth.from(today());
    }

    public LocalDateTime localTime(Instant moment) {
        return LocalDateTime.ofInstant(moment, zone()).truncatedTo(ChronoUnit.MINUTES);
    }

    public LocalDate dayOf(Instant moment) {
        return localTime(moment).toLocalDate();
    }

    public Instant instantOf(LocalDateTime localTime) {
        return localTime.atZone(zone()).toInstant();
    }

    /** The first moment of that day. */
    public Instant startOf(LocalDate day) {
        return day.atStartOfDay(zone()).toInstant();
    }

    private ZoneId zone() {
        return ZoneId.of(settings.current().timeZone());
    }
}
