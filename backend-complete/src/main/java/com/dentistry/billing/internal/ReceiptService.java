package com.dentistry.billing.internal;

import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

import com.dentistry.catalog.ServiceCatalog;
import com.dentistry.identity.CurrentUser;
import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.identity.Permission;
import com.dentistry.identity.UserDirectory;
import com.dentistry.patients.PatientDirectory;
import com.dentistry.scheduling.VisitDirectory;
import com.dentistry.scheduling.VisitInfo;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.DateSpan;
import com.dentistry.shared.RecordChanged;
import com.dentistry.shared.RecordType;
import com.dentistry.shared.web.ApiException;
import com.dentistry.treatments.TreatmentDirectory;
import com.dentistry.treatments.TreatmentInfo;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Receipts, from draft to paid. Everything that changes one first locks the visit, just as adding a treatment does.
 */
@Service
class ReceiptService {

    /** How far back the list of unpaid visits looks. */
    static final int COLLECT_DAYS = 30;

    private final ReceiptRepository receipts;
    private final PaymentRepository payments;
    private final ReceiptNumberRepository numbers;
    private final TreatmentDirectory treatments;
    private final VisitDirectory visits;
    private final ServiceCatalog services;
    private final PatientDirectory patients;
    private final UserDirectory users;
    private final CurrentUserProvider currentUser;
    private final ClinicClock clock;
    private final ReceiptResponses responses;
    private final ApplicationEventPublisher events;

    ReceiptService(ReceiptRepository receipts, PaymentRepository payments, ReceiptNumberRepository numbers,
                   TreatmentDirectory treatments, VisitDirectory visits, ServiceCatalog services,
                   PatientDirectory patients, UserDirectory users, CurrentUserProvider currentUser, ClinicClock clock,
                   ReceiptResponses responses, ApplicationEventPublisher events) {
        this.receipts = receipts;
        this.payments = payments;
        this.numbers = numbers;
        this.treatments = treatments;
        this.visits = visits;
        this.services = services;
        this.patients = patients;
        this.users = users;
        this.currentUser = currentUser;
        this.clock = clock;
        this.responses = responses;
        this.events = events;
    }

    /** Makes the draft of a visit, or opens the one that is there, filled with what is recorded in the visit now. */
    @Transactional
    ReceiptResponse draft(long bookingId) {
        VisitInfo visit = visits.getForChange(bookingId);
        Receipt receipt = receipts.findByBookingIdAndStatusNot(bookingId, ReceiptStatus.CANCELLED)
                .orElseGet(() -> new Receipt(visit, clock.instant()));
        if (receipt.getStatus() == ReceiptStatus.PAID) {
            throw ApiException.conflict("receipt_exists", "This visit already has a paid receipt");
        }
        List<TreatmentInfo> done = treatments.ofVisit(bookingId);
        if (done.isEmpty()) throw ApiException.conflict("nothing_to_bill", "No treatments were recorded in this visit");

        var service = services.byIds(done.stream().map(TreatmentInfo::serviceId).toList());
        receipt.follow(done, t -> service.get(t.serviceId()).defaultPrice());
        return responses.of(receipts.saveAndFlush(receipt));
    }

    @Transactional
    ReceiptResponse edit(long id, EditReceiptRequest req) {
        Receipt receipt = loadForChange(id);
        receipt.requireDraft();
        Map<Long, BigDecimal> prices = req.lines().stream().collect(
                toMap(EditReceiptRequest.Line::id, EditReceiptRequest.Line::price, (first, again) -> again));
        if (!prices.keySet().equals(receipt.getLines().stream().map(ReceiptLine::getId).collect(toSet()))) {
            throw receiptChanged(); // the treatments changed while this receipt was open
        }
        ReceiptResponse before = responses.forHistory(receipt);
        receipt.edit(prices, req.discountType(), req.discountValue(), req.taxRatePercent(), currentUser.current().id());
        keepHistory(receipt, before);
        return responses.of(receipt);
    }

    /** Takes the money: the number, the receipt and the payment are saved together or not at all. */
    @Transactional
    ReceiptResponse issueAndPay(long id, IssueRequest req) {
        Receipt receipt = loadForChange(id);
        receipt.requireDraft();
        boolean sameAsVisit = receipt.showsExactly(treatments.ofVisit(receipt.getBookingId()));
        if (!sameAsVisit || receipt.getTotal().compareTo(req.total()) != 0) throw receiptChanged();

        ReceiptResponse before = responses.forHistory(receipt);
        long me = currentUser.current().id();
        receipt.issue(numbers.take(), me, clock.instant());
        payments.save(new Payment(id, receipt.getTotal(), req.method(), me, receipt.getIssuedAt()));
        keepHistory(receipt, before);
        return responses.of(receipt);
    }

    /** Whoever took the money can undo a mistake on the same day. Later it needs somebody who may see the finances. */
    @Transactional
    ReceiptResponse cancel(long id, String reason) {
        Receipt receipt = loadForChange(id);
        receipt.requirePaid();
        CurrentUser me = currentUser.current();
        boolean ownOfToday = receipt.getIssuedBy() == me.id()
                && clock.dayOf(receipt.getIssuedAt()).equals(clock.today());
        if (!ownOfToday && !me.hasPermission(Permission.FINANCE_VIEW)) throw ApiException.forbidden();

        ReceiptResponse before = responses.forHistory(receipt);
        receipt.cancel(reason);
        keepHistory(receipt, before);
        return responses.of(receipt);
    }

    @Transactional(readOnly = true)
    ReceiptResponse open(long id) {
        return responses.of(receipts.findById(id).orElseThrow(ReceiptService::notFound));
    }

    /** Part of the patient's file, without drafts, newest first. */
    @Transactional(readOnly = true)
    List<ReceiptResponse> ofPatient(long patientId) {
        patients.get(patientId);
        return responses.of(receipts.findByPatientIdAndStatusNotOrderByIdDesc(patientId, ReceiptStatus.DRAFT));
    }

    @Transactional(readOnly = true)
    List<ReceiptResponse> issued(DateSpan span) {
        return responses.of(receipts.findIssued(clock.startOf(span.from()), clock.startOf(span.to().plusDays(1))));
    }

    /** Finished visits of the last weeks without a paid receipt, so nobody leaves without paying unnoticed. */
    @Transactional(readOnly = true)
    List<ToCollectResponse> toCollect() {
        List<VisitInfo> finished = visits.completedSince(clock.today().minusDays(COLLECT_DAYS));
        var paid = receipts.findByBookingIdInAndStatus(finished.stream().map(VisitInfo::bookingId).toList(),
                ReceiptStatus.PAID).stream().map(Receipt::getBookingId).collect(toSet());
        List<VisitInfo> open = finished.stream().filter(v -> !paid.contains(v.bookingId())).toList();
        var patient = patients.byIds(open.stream().map(VisitInfo::patientId).toList());
        var name = users.namesOf(open.stream().map(VisitInfo::dentistId).toList());
        return open.stream().map(v -> new ToCollectResponse(v.bookingId(), patient.get(v.patientId()).fullName(),
                name.get(v.dentistId()), v.start())).toList();
    }

    private Receipt loadForChange(long id) {
        long bookingId = receipts.findBookingId(id).orElseThrow(ReceiptService::notFound);
        visits.getForChange(bookingId);
        return receipts.findForUpdate(id).orElseThrow(ReceiptService::notFound);
    }

    private void keepHistory(Receipt receipt, ReceiptResponse before) {
        events.publishEvent(new RecordChanged(RecordType.RECEIPT, receipt.getId(), currentUser.current().id(), before,
                responses.forHistory(receipt)));
    }

    private static ApiException receiptChanged() {
        return ApiException.conflict("receipt_changed", "The receipt changed. Check it again");
    }

    private static ApiException notFound() {
        return ApiException.notFound("Receipt");
    }
}
