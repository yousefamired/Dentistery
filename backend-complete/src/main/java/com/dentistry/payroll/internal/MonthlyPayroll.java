package com.dentistry.payroll.internal;

import com.dentistry.shared.Money;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.YearMonth;

/**
 * The hours of one employee in one month, with a copy of the salary and the multiplier they are paid with. Because of
 * the copy, a raise or another multiplier next year never changes this month.
 */
@Entity
@Table(name = "monthly_payroll")
class MonthlyPayroll {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private YearMonth month;
    private BigDecimal monthlySalary;
    private int daysPerWeek;
    private BigDecimal hoursPerDay;
    private BigDecimal extraHours = BigDecimal.ZERO;
    private BigDecimal missingHours = BigDecimal.ZERO;
    private BigDecimal overtimeMultiplier;

    protected MonthlyPayroll() {} // for JPA

    MonthlyPayroll(long userId, YearMonth month, SalaryCalculator.Terms terms, BigDecimal overtimeMultiplier) {
        this.userId = userId;
        this.month = month;
        this.overtimeMultiplier = overtimeMultiplier;
        followTerms(terms);
    }

    final void followTerms(SalaryCalculator.Terms terms) {
        monthlySalary = terms.monthlySalary();
        daysPerWeek = terms.daysPerWeek();
        hoursPerDay = terms.hoursPerDay();
    }

    void enterHours(BigDecimal extra, BigDecimal missing) {
        extraHours = Money.round(extra);
        missingHours = Money.round(missing);
    }

    PayrollRowResponse toRow(String fullName) {
        var terms = new SalaryCalculator.Terms(monthlySalary, daysPerWeek, hoursPerDay);
        return new PayrollRowResponse(userId, fullName, monthlySalary, SalaryCalculator.hourPrice(terms), extraHours,
                missingHours, SalaryCalculator.finalSalary(terms, extraHours, missingHours, overtimeMultiplier));
    }

    Long getUserId() { return userId; }
    YearMonth getMonth() { return month; }
    BigDecimal getOvertimeMultiplier() { return overtimeMultiplier; }
}
