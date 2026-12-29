package com.dentistry.scheduling.internal;

import com.dentistry.catalog.ServiceName;
import com.dentistry.scheduling.BookingStatus;
import java.time.Instant;
import java.time.LocalDateTime;

/** {@code start} is a clinic time such as 2027-01-04T10:30. The two real times are exact moments. */
record BookingResponse(long id, long patientId, String patientName, String patientPhone, long dentistId,
                       String dentistName, long serviceId, ServiceName service, LocalDateTime start, int minutes,
                       BookingStatus status, Instant actualStart, Instant actualEnd, boolean lateCancellation,
                       String createdByName) {}
