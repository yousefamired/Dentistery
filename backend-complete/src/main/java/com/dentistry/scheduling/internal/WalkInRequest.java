package com.dentistry.scheduling.internal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Somebody who is here without a booking. The start is now. */
record WalkInRequest(@NotNull Long patientId, @NotNull Long dentistId, @NotNull Long serviceId,
                     @NotNull @Min(5) @Max(480) Integer minutes) {}
