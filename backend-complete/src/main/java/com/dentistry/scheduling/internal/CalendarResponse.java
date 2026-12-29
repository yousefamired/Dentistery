package com.dentistry.scheduling.internal;

import java.time.LocalDate;
import java.util.List;

record CalendarResponse(List<Day> days, List<BookingResponse> bookings) {

    /** The working hours of one dentist on one date. */
    record Day(LocalDate date, long dentistId, List<TimeRange> hours) {}
}
