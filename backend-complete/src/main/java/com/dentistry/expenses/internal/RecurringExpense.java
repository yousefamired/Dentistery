package com.dentistry.expenses.internal;

import com.dentistry.shared.Money;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.YearMonth;

/** A cost that comes back every month, such as rent, with its usual amount. */
@Entity
@Table(name = "recurring_expense")
class RecurringExpense {

    /** For the change history. */
    record Details(String name, BigDecimal usualAmount, boolean active, YearMonth from) {}

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private BigDecimal usualAmount;
    private boolean active;
    /** The first month that gets this cost. */
    private YearMonth filledFrom;

    protected RecurringExpense() {} // for JPA

    RecurringExpense(RecurringExpenseRequest req, YearMonth thisMonth) {
        filledFrom = thisMonth;
        change(req, thisMonth);
    }

    final void change(RecurringExpenseRequest req, YearMonth thisMonth) {
        if (req.active() && !active) filledFrom = thisMonth; // nothing for the time it was stopped
        name = req.name().strip();
        usualAmount = Money.round(req.usualAmount());
        active = req.active();
    }

    Details toDetails() {
        return new Details(name, usualAmount, active, filledFrom);
    }

    RecurringExpenseResponse toResponse() {
        return new RecurringExpenseResponse(id, name, usualAmount, active);
    }

    Long getId() {
        return id;
    }
}
