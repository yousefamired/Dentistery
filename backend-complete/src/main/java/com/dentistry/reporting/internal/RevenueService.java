package com.dentistry.reporting.internal;

import com.dentistry.billing.BillingReport;
import com.dentistry.identity.UserDirectory;
import com.dentistry.shared.DateSpan;
import java.util.Comparator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The clinic's income, by month and by dentist. */
@Service
class RevenueService {

    private final BillingReport billing;
    private final UserDirectory users;

    RevenueService(BillingReport billing, UserDirectory users) {
        this.billing = billing;
        this.users = users;
    }

    @Transactional(readOnly = true)
    RevenueResponse revenue(DateSpan span) {
        BillingReport.Income income = billing.income(span.from(), span.to());
        var name = users.namesOf(income.byDentist().keySet());
        var byMonth = income.byMonth().entrySet().stream()
                .map(e -> new RevenueResponse.Month(e.getKey(), e.getValue())).toList();
        var byDentist = income.byDentist().entrySet().stream()
                .map(e -> new RevenueResponse.Dentist(e.getKey(), name.get(e.getKey()), e.getValue()))
                .sorted(Comparator.comparing(RevenueResponse.Dentist::total).reversed()
                        .thenComparing(RevenueResponse.Dentist::dentistName)).toList();
        return new RevenueResponse(income.total(), income.receipts(), byMonth, byDentist);
    }
}
