package com.dentistry.scheduling.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

record WeekRequest(@NotNull LocalDate effectiveFrom,
                   @NotNull Map<DayOfWeek, @NotNull List<@NotNull @Valid TimeRange>> week) {}
