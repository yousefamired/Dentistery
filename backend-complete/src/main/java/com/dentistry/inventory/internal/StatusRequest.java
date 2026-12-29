package com.dentistry.inventory.internal;

import jakarta.validation.constraints.NotNull;

record StatusRequest(@NotNull InstrumentStatus status) {}
