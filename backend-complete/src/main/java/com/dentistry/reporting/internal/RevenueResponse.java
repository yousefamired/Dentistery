package com.dentistry.reporting.internal;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

record RevenueResponse(BigDecimal total, int receipts, List<Month> byMonth, List<Dentist> byDentist) {

    record Month(YearMonth month, BigDecimal total) {}

    record Dentist(long dentistId, String dentistName, BigDecimal total) {}
}
