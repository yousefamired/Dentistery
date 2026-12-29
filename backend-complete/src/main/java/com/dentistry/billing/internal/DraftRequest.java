package com.dentistry.billing.internal;

import jakarta.validation.constraints.NotNull;

record DraftRequest(@NotNull Long bookingId) {}
