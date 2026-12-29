package com.dentistry.scheduling.internal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

record MoveRequest(@NotNull LocalDateTime start, @NotNull @Min(5) @Max(480) Integer minutes) {

    MoveRequest {
        if (start != null) start = start.truncatedTo(ChronoUnit.MINUTES);
    }
}
