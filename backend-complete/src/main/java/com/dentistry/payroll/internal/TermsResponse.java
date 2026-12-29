package com.dentistry.payroll.internal;

import java.math.BigDecimal;
import java.time.LocalDate;

record TermsResponse(BigDecimal monthlySalary, int daysPerWeek, BigDecimal hoursPerDay, LocalDate effectiveFrom) {}
