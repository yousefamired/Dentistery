package com.dentistry.scheduling.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** An empty list = a day off. */
record DayRequest(@NotNull List<@NotNull @Valid TimeRange> hours) {}
