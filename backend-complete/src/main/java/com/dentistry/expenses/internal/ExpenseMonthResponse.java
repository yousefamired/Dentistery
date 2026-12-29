package com.dentistry.expenses.internal;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

record ExpenseMonthResponse(YearMonth month, BigDecimal total, List<ExpenseResponse> items) {}
