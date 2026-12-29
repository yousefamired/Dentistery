package com.dentistry.payroll.internal;

import com.dentistry.shared.Money;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** What one employee earns, from a date until newer terms start. */
@Entity
@Table(name = "salary_terms")
class SalaryTerms {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private BigDecimal monthlySalary;
    private int daysPerWeek;
    private BigDecimal hoursPerDay;
    private LocalDate effectiveFrom;

    protected SalaryTerms() {} // for JPA

    SalaryTerms(long userId, LocalDate effectiveFrom) {
        this.userId = userId;
        this.effectiveFrom = effectiveFrom;
    }

    void change(TermsRequest req) {
        monthlySalary = Money.round(req.monthlySalary());
        daysPerWeek = req.daysPerWeek();
        hoursPerDay = Money.round(req.hoursPerDay());
    }

    SalaryCalculator.Terms toTerms() {
        return new SalaryCalculator.Terms(monthlySalary, daysPerWeek, hoursPerDay);
    }

    TermsResponse toResponse() {
        return new TermsResponse(monthlySalary, daysPerWeek, hoursPerDay, effectiveFrom);
    }
}
