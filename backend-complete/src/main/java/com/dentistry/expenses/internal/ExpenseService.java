package com.dentistry.expenses.internal;

import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.Money;
import com.dentistry.shared.RecordChanged;
import com.dentistry.shared.RecordType;
import com.dentistry.shared.web.ApiException;
import java.time.YearMonth;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What the clinic really paid, month by month. */
@Service
class ExpenseService {

    private final MonthlyExpenseRepository expenses;
    private final CurrentUserProvider currentUser;
    private final ClinicClock clock;
    private final ApplicationEventPublisher events;

    ExpenseService(MonthlyExpenseRepository expenses, CurrentUserProvider currentUser, ClinicClock clock,
                   ApplicationEventPublisher events) {
        this.expenses = expenses;
        this.currentUser = currentUser;
        this.clock = clock;
        this.events = events;
    }

    /** Adds the monthly costs to every month that began since the last time. */
    @Transactional
    void openMonths() {
        expenses.fillMonths(clock.thisMonth().atDay(1));
    }

    /** Opens the month first, so it is right even if MonthOpener has not looked since midnight. */
    @Transactional
    ExpenseMonthResponse month(YearMonth month) {
        openMonths();
        var items = expenses.findByMonthOrderById(month).stream().map(MonthlyExpense::toResponse).toList();
        return new ExpenseMonthResponse(month, Money.sum(items.stream().map(ExpenseResponse::amount)), items);
    }

    @Transactional
    ExpenseResponse addOneOff(YearMonth month, ExpenseRequest req) {
        var added = expenses.save(new MonthlyExpense(month, req)).toResponse();
        keepHistory(null, added);
        return added;
    }

    @Transactional
    ExpenseResponse update(long id, ExpenseRequest req) {
        MonthlyExpense expense = expenses.findForUpdate(id).orElseThrow(() -> ApiException.notFound("Expense"));
        ExpenseResponse before = expense.toResponse();
        expense.change(req);
        keepHistory(before, expense.toResponse());
        return expense.toResponse();
    }

    private void keepHistory(ExpenseResponse before, ExpenseResponse after) {
        events.publishEvent(new RecordChanged(RecordType.EXPENSE, after.id(), currentUser.current().id(), before, after));
    }
}
