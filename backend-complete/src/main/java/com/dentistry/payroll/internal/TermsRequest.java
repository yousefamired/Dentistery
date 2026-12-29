package com.dentistry.payroll.internal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

record TermsRequest(@NotNull @DecimalMin("0") @DecimalMax("10000000") @Digits(integer = 9, fraction = 10) BigDecimal monthlySalary,
                    @NotNull @Min(1) @Max(7) Integer daysPerWeek,
                    @NotNull @DecimalMin("0.25") @DecimalMax("24") @Digits(integer = 9, fraction = 10) BigDecimal hoursPerDay,
                    @NotNull LocalDate effectiveFrom) {}
