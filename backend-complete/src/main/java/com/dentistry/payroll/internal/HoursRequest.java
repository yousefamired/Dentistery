package com.dentistry.payroll.internal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** 744 is every hour of a month with 31 days. */
record HoursRequest(@NotNull @DecimalMin("0") @DecimalMax("744") @Digits(integer = 9, fraction = 10) BigDecimal extraHours,
                    @NotNull @DecimalMin("0") @DecimalMax("744") @Digits(integer = 9, fraction = 10) BigDecimal missingHours) {}
