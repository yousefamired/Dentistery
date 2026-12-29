package com.dentistry.inventory.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record AddInstrumentRequest(@NotBlank @Size(max = 120) String name) {}
