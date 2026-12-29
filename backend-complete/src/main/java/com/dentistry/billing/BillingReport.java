package com.dentistry.billing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.SortedMap;

/**
 * Public API of the billing module: what the clinic earned. Money counts on the day it was paid, and a cancelled
 * receipt doesn't count at all. Whoever calls this must have checked that the user may see money.
 */
public interface BillingReport {

    /** Both days included. */
    Income income(LocalDate from, LocalDate to);

    BigDecimal incomeOfDentist(long dentistId, YearMonth month);

    /**
     * @param byMonth   every month of the period, also those without income
     * @param byDentist by user id, only dentists with income
     */
    record Income(BigDecimal total, int receipts, SortedMap<YearMonth, BigDecimal> byMonth,
                  Map<Long, BigDecimal> byDentist) {}
}
