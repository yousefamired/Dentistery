package com.dentistry.payroll.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The salary of one month: the fixed salary, plus extra hours at the hour price times the multiplier, minus missing
 * hours at the hour price. Plain Java with no database, so it is easy to test.
 *
 * <p>An average month has 52 / 12 weeks. So: hour price = salary × 12 ÷ (days × hours × 52).
 *
 * <p>Only the results are rounded, not the steps between. That is why the final salary is worked out as one fraction
 * and not with the rounded hour price: 10,000 for 4 days of 5 hours, plus 6 and minus 3 hours, is 10,346.15.
 */
final class SalaryCalculator {

    private static final BigDecimal WEEKS = new BigDecimal("52");
    private static final BigDecimal MONTHS = new BigDecimal("12");

    record Terms(BigDecimal monthlySalary, int daysPerWeek, BigDecimal hoursPerDay) {

        BigDecimal hoursPerYear() {
            return hoursPerDay.multiply(BigDecimal.valueOf(daysPerWeek)).multiply(WEEKS);
        }

        BigDecimal salaryPerYear() {
            return monthlySalary.multiply(MONTHS);
        }
    }

    private SalaryCalculator() {}

    static BigDecimal hourPrice(Terms terms) {
        return divide(terms.salaryPerYear(), terms.hoursPerYear());
    }

    static BigDecimal finalSalary(Terms terms, BigDecimal extraHours, BigDecimal missingHours, BigDecimal multiplier) {
        BigDecimal paidHours = extraHours.multiply(multiplier).subtract(missingHours);
        // salary + paidHours × salaryPerYear ÷ hoursPerYear, with everything above one line
        BigDecimal above = terms.monthlySalary().multiply(terms.hoursPerYear())
                .add(paidHours.multiply(terms.salaryPerYear()));
        return divide(above, terms.hoursPerYear());
    }

    private static BigDecimal divide(BigDecimal above, BigDecimal below) {
        return above.divide(below, 2, RoundingMode.HALF_UP);
    }
}
