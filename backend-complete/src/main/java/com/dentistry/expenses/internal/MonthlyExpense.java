package com.dentistry.expenses.internal;

import com.dentistry.shared.Money;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.YearMonth;

/** What was really paid in one month. Changing it never changes the usual amount or another month. */
@Entity
@Table(name = "monthly_expense")
class MonthlyExpense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private YearMonth month;
    private String name;
    private BigDecimal amount;
    /** Empty = only in this month. Filled in by the database, see MonthlyExpenseRepository. */
    private Long recurringExpenseId;

    protected MonthlyExpense() {} // for JPA

    MonthlyExpense(YearMonth month, ExpenseRequest req) {
        this.month = month;
        change(req);
    }

    final void change(ExpenseRequest req) {
        name = req.name().strip();
        amount = Money.round(req.amount());
    }

    ExpenseResponse toResponse() {
        return new ExpenseResponse(id, name, amount, recurringExpenseId != null);
    }
}
