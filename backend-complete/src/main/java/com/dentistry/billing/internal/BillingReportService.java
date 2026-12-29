package com.dentistry.billing.internal;

import com.dentistry.billing.BillingReport;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class BillingReportService implements BillingReport {

    private final ReceiptRepository receipts;
    private final ClinicClock clock;

    BillingReportService(ReceiptRepository receipts, ClinicClock clock) {
        this.receipts = receipts;
        this.clock = clock;
    }

    @Override
    public Income income(LocalDate from, LocalDate to) {
        List<Receipt> paid = paid(from, to);
        var byMonth = new TreeMap<YearMonth, BigDecimal>();
        for (var m = YearMonth.from(from); !m.isAfter(YearMonth.from(to)); m = m.plusMonths(1)) byMonth.put(m, Money.ZERO);
        var byDentist = new HashMap<Long, BigDecimal>();
        for (Receipt r : paid) {
            byMonth.merge(YearMonth.from(clock.dayOf(r.getIssuedAt())), r.getTotal(), BigDecimal::add);
            byDentist.merge(r.getDentistId(), r.getTotal(), BigDecimal::add);
        }
        return new Income(sum(paid), paid.size(), byMonth, byDentist);
    }

    @Override
    public BigDecimal incomeOfDentist(long dentistId, YearMonth month) {
        return sum(paid(month.atDay(1), month.atEndOfMonth()).stream()
                .filter(r -> r.getDentistId() == dentistId).toList());
    }

    private List<Receipt> paid(LocalDate from, LocalDate to) {
        return receipts.findIssued(clock.startOf(from), clock.startOf(to.plusDays(1))).stream()
                .filter(r -> r.getStatus() == ReceiptStatus.PAID).toList();
    }

    private static BigDecimal sum(List<Receipt> receipts) {
        return Money.sum(receipts.stream().map(Receipt::getTotal));
    }
}
