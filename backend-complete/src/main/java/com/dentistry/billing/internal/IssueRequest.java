package com.dentistry.billing.internal;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** {@code total} is the amount the receptionist saw and the patient paid. */
record IssueRequest(@NotNull PaymentMethod method, @NotNull BigDecimal total) {}
