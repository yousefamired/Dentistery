package com.dentistry.expenses.internal;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Fills new months with the monthly costs. It also looks right after the start, so a computer that was off catches up. */
@Component
class MonthOpener {

    private final ExpenseService expenses;

    MonthOpener(ExpenseService expenses) {
        this.expenses = expenses;
    }

    @Scheduled(initialDelayString = "${dentistry.month-opener.first-look}",
            fixedDelayString = "${dentistry.month-opener.every}")
    void openMonths() {
        expenses.openMonths();
    }
}
