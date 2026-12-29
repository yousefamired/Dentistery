package com.dentistry.scheduling;

import java.time.LocalDateTime;

/** A booking as other modules see it. {@code start} is the planned start, in the clinic's time. */
public record VisitInfo(long bookingId, long patientId, long dentistId, long serviceId, LocalDateTime start,
                        BookingStatus status, boolean lateCancellation) {}
