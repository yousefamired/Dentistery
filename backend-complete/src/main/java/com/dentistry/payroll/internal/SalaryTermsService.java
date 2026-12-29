package com.dentistry.payroll.internal;

import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.identity.StaffMember;
import com.dentistry.identity.UserDirectory;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.RecordChanged;
import com.dentistry.shared.RecordType;
import com.dentistry.shared.web.ApiException;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class SalaryTermsService {

    private final SalaryTermsRepository terms;
    private final MonthlyPayrollRepository payrolls;
    private final UserDirectory users;
    private final CurrentUserProvider currentUser;
    private final ClinicClock clock;
    private final ApplicationEventPublisher events;

    SalaryTermsService(SalaryTermsRepository terms, MonthlyPayrollRepository payrolls, UserDirectory users,
                       CurrentUserProvider currentUser, ClinicClock clock, ApplicationEventPublisher events) {
        this.terms = terms;
        this.payrolls = payrolls;
        this.users = users;
        this.currentUser = currentUser;
        this.clock = clock;
        this.events = events;
    }

    @Transactional(readOnly = true)
    List<EmployeeTermsResponse> list() {
        return users.active().stream().filter(Employees::isEmployee).map(this::response).toList();
    }

    /** New terms from a date on. Older ones stay. */
    @Transactional
    EmployeeTermsResponse change(long userId, TermsRequest req) {
        StaffMember person = users.get(userId);
        if (!Employees.isEmployee(person)) throw ApiException.notFound("Employee");

        terms.lockEmployee(userId);
        // What counted on that day until now. The newest terms may be a raise that is planned for later.
        TermsResponse before = terms.findFirstByUserIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(userId, req.effectiveFrom())
                .map(SalaryTerms::toResponse).orElse(null);
        var changed = terms.findByUserIdAndEffectiveFrom(userId, req.effectiveFrom())
                .orElseGet(() -> new SalaryTerms(userId, req.effectiveFrom()));
        changed.change(req);
        terms.saveAndFlush(changed);

        // Hours may already be entered for this month. Past months never change.
        for (MonthlyPayroll p : payrolls.findByUserIdAndMonthGreaterThanEqual(userId, clock.thisMonth())) {
            terms.findFirstByUserIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(userId, p.getMonth().atEndOfMonth())
                    .ifPresent(t -> p.followTerms(t.toTerms()));
        }
        events.publishEvent(new RecordChanged(RecordType.SALARY_TERMS, userId, currentUser.current().id(), before,
                changed.toResponse()));
        return response(person);
    }

    private EmployeeTermsResponse response(StaffMember person) {
        return new EmployeeTermsResponse(person.id(), person.fullName(),
                terms.findFirstByUserIdOrderByEffectiveFromDesc(person.id()).map(SalaryTerms::toResponse).orElse(null));
    }
}
