package com.dentistry.expenses.internal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

record RecurringExpenseRequest(@NotBlank @Size(max = 120) String name,
                               @NotNull @DecimalMin("0") @DecimalMax("100000000") @Digits(integer = 9, fraction = 10) BigDecimal usualAmount,
                               @NotNull Boolean active) {}
