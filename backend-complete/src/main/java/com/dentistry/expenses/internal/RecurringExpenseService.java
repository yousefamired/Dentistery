package com.dentistry.expenses.internal;

import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.RecordChanged;
import com.dentistry.shared.RecordType;
import com.dentistry.shared.web.ApiException;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The list of costs that come back every month. */
@Service
class RecurringExpenseService {

    private final RecurringExpenseRepository recurring;
    private final ExpenseService expenses;
    private final CurrentUserProvider currentUser;
    private final ClinicClock clock;
    private final ApplicationEventPublisher events;

    RecurringExpenseService(RecurringExpenseRepository recurring, ExpenseService expenses,
                            CurrentUserProvider currentUser, ClinicClock clock, ApplicationEventPublisher events) {
        this.recurring = recurring;
        this.expenses = expenses;
        this.currentUser = currentUser;
        this.clock = clock;
        this.events = events;
    }

    @Transactional(readOnly = true)
    List<RecurringExpenseResponse> list() {
        return recurring.findAll(Sort.by("id")).stream().map(RecurringExpense::toResponse).toList();
    }

    @Transactional
    RecurringExpenseResponse add(RecurringExpenseRequest req) {
        RecurringExpense added = recurring.save(new RecurringExpense(req, clock.thisMonth()));
        keepHistory(added, null);
        return added.toResponse();
    }

    @Transactional
    RecurringExpenseResponse update(long id, RecurringExpenseRequest req) {
        expenses.openMonths(); // the months until now still get the old amount
        RecurringExpense expense = recurring.findForUpdate(id).orElseThrow(() -> ApiException.notFound("Expense"));
        var before = expense.toDetails();
        expense.change(req, clock.thisMonth());
        keepHistory(expense, before);
        return expense.toResponse();
    }

    private void keepHistory(RecurringExpense expense, RecurringExpense.Details before) {
        events.publishEvent(new RecordChanged(RecordType.RECURRING_EXPENSE, expense.getId(),
                currentUser.current().id(), before, expense.toDetails()));
    }
}
