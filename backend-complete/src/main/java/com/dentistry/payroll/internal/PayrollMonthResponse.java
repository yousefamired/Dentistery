package com.dentistry.payroll.internal;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

record PayrollMonthResponse(YearMonth month, BigDecimal overtimeMultiplier, BigDecimal total,
                            List<PayrollRowResponse> rows) {}
