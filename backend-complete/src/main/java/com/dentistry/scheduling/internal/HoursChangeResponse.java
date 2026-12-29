package com.dentistry.scheduling.internal;

import java.util.List;

/** The bookings that don't fit the new hours. With dryRun they are only shown, otherwise they now need a new time. */
record HoursChangeResponse(List<BookingResponse> clashes) {}
