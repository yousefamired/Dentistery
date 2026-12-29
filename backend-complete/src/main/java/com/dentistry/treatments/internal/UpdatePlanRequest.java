package com.dentistry.treatments.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

record UpdatePlanRequest(@NotBlank @Size(max = 2000) String description, @NotNull PlanStatus status) {}
