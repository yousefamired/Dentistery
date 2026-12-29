package com.dentistry.patients.internal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

record AlertsRequest(@NotNull @Size(max = 50) List<@NotNull @Size(max = 1000) String> alerts) {}
