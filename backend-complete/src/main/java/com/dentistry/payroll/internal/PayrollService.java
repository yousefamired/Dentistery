package com.dentistry.payroll.internal;

import static java.util.stream.Collectors.toMap;

import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.identity.StaffMember;
import com.dentistry.identity.UserDirectory;
import com.dentistry.settings.ClinicSettingsProvider;
import com.dentistry.shared.Money;
import com.dentistry.shared.RecordChanged;
import com.dentistry.shared.RecordType;
import com.dentistry.shared.web.ApiException;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The salaries of one month. Until hours are entered, a month is only worked out and not saved. */
@Service
class PayrollService {

    private final MonthlyPayrollRepository payrolls;
    private final SalaryTermsRepository terms;
    private final UserDirectory users;
    private final ClinicSettingsProvider settings;
    private final CurrentUserProvider currentUser;
    private final ApplicationEventPublisher events;

    PayrollService(MonthlyPayrollRepository payrolls, SalaryTermsRepository terms, UserDirectory users,
                   ClinicSettingsProvider settings, CurrentUserProvider currentUser, ApplicationEventPublisher events) {
        this.payrolls = payrolls;
        this.terms = terms;
        this.users = users;
        this.settings = settings;
        this.currentUser = currentUser;
        this.events = events;
    }

    /** Receptionists and assistants who work here now, and people who left if hours were entered for them. */
    @Transactional(readOnly = true)
    PayrollMonthResponse month(YearMonth month) {
        List<MonthlyPayroll> entered = payrolls.findByMonthOrderById(month);
        Map<Long, MonthlyPayroll> saved = entered.stream().collect(toMap(MonthlyPayroll::getUserId, Function.identity()));
        var rows = new ArrayList<PayrollRowResponse>();
        for (StaffMember person : users.all()) {
            MonthlyPayroll payroll = saved.get(person.id());
            if (payroll == null && Employees.isEmployee(person)) payroll = workedOut(person.id(), month).orElse(null);
            if (payroll != null) rows.add(payroll.toRow(person.fullName()));
        }
        BigDecimal multiplier = entered.isEmpty() ? currentMultiplier() : entered.getFirst().getOvertimeMultiplier();
        return new PayrollMonthResponse(month, multiplier, Money.sum(rows.stream().map(PayrollRowResponse::finalSalary)), rows);
    }

    @Transactional
    PayrollRowResponse enterHours(YearMonth month, long userId, HoursRequest req) {
        StaffMember person = users.get(userId);
        terms.lockEmployee(userId);
        MonthlyPayroll payroll = payrolls.findByUserIdAndMonth(userId, month).or(() -> workedOut(userId, month))
                .orElseThrow(() -> ApiException.conflict("no_salary_terms", "Set the salary first"));
        PayrollRowResponse before = payroll.toRow(person.fullName());
        payroll.enterHours(req.extraHours(), req.missingHours());
        payrolls.saveAndFlush(payroll);
        PayrollRowResponse after = payroll.toRow(person.fullName());
        events.publishEvent(new RecordChanged(RecordType.PAYROLL, userId, currentUser.current().id(), before, after,
                Map.of("month", month)));
        return after;
    }

    /** Not saved yet: the salary that counts on the last day of the month, without extra or missing hours. */
    private Optional<MonthlyPayroll> workedOut(long userId, YearMonth month) {
        return terms.findFirstByUserIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(userId, month.atEndOfMonth())
                .map(t -> new MonthlyPayroll(userId, month, t.toTerms(), currentMultiplier()));
    }

    private BigDecimal currentMultiplier() {
        return settings.current().overtimeMultiplier();
    }
}
