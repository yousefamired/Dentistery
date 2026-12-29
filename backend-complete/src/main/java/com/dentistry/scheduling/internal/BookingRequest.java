package com.dentistry.scheduling.internal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

record BookingRequest(@NotNull Long patientId, @NotNull Long dentistId, @NotNull Long serviceId,
                      @NotNull LocalDateTime start, @NotNull @Min(5) @Max(480) Integer minutes) {

    BookingRequest {
        if (start != null) start = start.truncatedTo(ChronoUnit.MINUTES);
    }
}
