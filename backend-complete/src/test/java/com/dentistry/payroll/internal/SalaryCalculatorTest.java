package com.dentistry.payroll.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.dentistry.payroll.internal.SalaryCalculator.Terms;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SalaryCalculatorTest {

    /** 10,000 a month for 4 days of 5 hours. One hour is 115.384615... */
    static final Terms EXAMPLE = terms("10000", 4, "5");

    /** With the hour price rounded first it would be 10,346.14. */
    @Test
    void theExampleOfTheSpecIsRoundedOnlyOnce() {
        assertThat(SalaryCalculator.hourPrice(EXAMPLE)).isEqualByComparingTo("115.38");
        assertThat(salary(EXAMPLE, "6", "3", "1.00")).isEqualTo("10346.15");
    }

    @ParameterizedTest
    @CsvSource({"6, 3, 1.5, 10692.31", "6, 3, 2, 11038.46", "0, 3, 2, 9653.85", "6, 0, 1.25, 10865.38"})
    void theMultiplierCountsForExtraHoursOnly(String extra, String missing, String multiplier, String expected) {
        assertThat(salary(EXAMPLE, extra, missing, multiplier)).isEqualTo(expected);
    }

    @Test
    void withoutExtraOrMissingHoursItIsTheFixedSalary() {
        assertThat(salary(EXAMPLE, "0", "0", "5")).isEqualTo("10000.00");
        assertThat(salary(EXAMPLE, "4", "4", "1")).isEqualTo("10000.00");
        assertThat(salary(terms("3333.33", 3, "7.25"), "0", "0", "1.5")).isEqualTo("3333.33");
    }

    @Test
    void aSalaryOfZeroStaysZero() {
        Terms volunteer = terms("0", 5, "8");
        assertThat(SalaryCalculator.hourPrice(volunteer)).isEqualByComparingTo("0");
        assertThat(salary(volunteer, "10", "2", "1.5")).isEqualTo("0.00");
    }

    /** 5,200 for 5 days of 8 hours is 30 an hour. A quarter of an hour at 1.25 is 9.375. */
    @Test
    void halfACentGoesUp() {
        assertThat(salary(terms("5200", 5, "8"), "0.25", "0", "1.25")).isEqualTo("5209.38");
        assertThat(SalaryCalculator.hourPrice(terms("52", 4, "8"))).isEqualByComparingTo("0.38");
    }

    private static Terms terms(String salary, int days, String hours) {
        return new Terms(new BigDecimal(salary), days, new BigDecimal(hours));
    }

    private static String salary(Terms terms, String extra, String missing, String multiplier) {
        return SalaryCalculator.finalSalary(terms, new BigDecimal(extra), new BigDecimal(missing),
                new BigDecimal(multiplier)).toString();
    }
}
