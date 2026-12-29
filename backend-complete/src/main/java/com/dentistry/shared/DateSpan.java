package com.dentistry.shared;

import com.dentistry.shared.web.ApiException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** The days a screen asks for, both ends included. */
public record DateSpan(LocalDate from, LocalDate to) {

    private static final LocalDate EARLIEST = LocalDate.of(1900, 1, 1);
    private static final LocalDate LATEST = LocalDate.of(2200, 1, 1);

    /** @param maxDays more than any screen shows, and far less than what would keep the server busy */
    public static DateSpan of(LocalDate from, LocalDate to, int maxDays) {
        if (from.isBefore(EARLIEST) || to.isAfter(LATEST)) throw ApiException.invalid("Not a sensible date");
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days < 1 || days > maxDays) throw ApiException.invalid("Ask for 1 to " + maxDays + " days");
        return new DateSpan(from, to);
    }

    public static DateSpan of(YearMonth month) {
        return of(month.atDay(1), month.atEndOfMonth(), 31);
    }

    public List<LocalDate> days() {
        return from.datesUntil(to.plusDays(1)).toList();
    }
}
