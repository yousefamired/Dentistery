package com.dentistry.billing.internal;

import static java.util.stream.Collectors.toMap;

import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.patients.PatientDirectory;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.DateSpan;
import com.dentistry.shared.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What one person collected on one day, to compare with the money in the drawer. */
@Service
class CashService {

    private final PaymentRepository payments;
    private final ReceiptRepository receipts;
    private final PatientDirectory patients;
    private final CurrentUserProvider currentUser;
    private final ClinicClock clock;

    CashService(PaymentRepository payments, ReceiptRepository receipts, PatientDirectory patients,
                CurrentUserProvider currentUser, ClinicClock clock) {
        this.payments = payments;
        this.receipts = receipts;
        this.patients = patients;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    MyCashResponse mine(LocalDate date) {
        DateSpan day = DateSpan.of(date, date, 1);
        List<Payment> mine = payments.findReceived(currentUser.current().id(), clock.startOf(day.from()),
                clock.startOf(day.to().plusDays(1)));
        var receipt = receipts.findAllById(mine.stream().map(Payment::getReceiptId).toList()).stream()
                .collect(toMap(Receipt::getId, Function.identity()));
        var patient = patients.byIds(receipt.values().stream().map(Receipt::getPatientId).toList());
        var lines = mine.stream().map(p -> {
            Receipt r = receipt.get(p.getReceiptId());
            return new MyCashResponse.Line(r.getId(), r.getNumber(), patient.get(r.getPatientId()).fullName(),
                    p.getAmount(), p.getMethod(), p.getReceivedAt(), r.getStatus() == ReceiptStatus.CANCELLED);
        }).toList();
        return new MyCashResponse(date, total(lines, PaymentMethod.CASH), total(lines, PaymentMethod.CARD), lines);
    }

    private static BigDecimal total(List<MyCashResponse.Line> lines, PaymentMethod method) {
        return Money.sum(lines.stream().filter(l -> l.method() == method && !l.cancelled())
                .map(MyCashResponse.Line::amount));
    }
}
