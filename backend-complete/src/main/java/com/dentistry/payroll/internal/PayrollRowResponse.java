package com.dentistry.payroll.internal;

import java.math.BigDecimal;

record PayrollRowResponse(long userId, String fullName, BigDecimal monthlySalary, BigDecimal hourPrice,
                          BigDecimal extraHours, BigDecimal missingHours, BigDecimal finalSalary) {}
