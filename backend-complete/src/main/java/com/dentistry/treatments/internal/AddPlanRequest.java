package com.dentistry.treatments.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record AddPlanRequest(@NotBlank @Size(max = 2000) String description) {}
