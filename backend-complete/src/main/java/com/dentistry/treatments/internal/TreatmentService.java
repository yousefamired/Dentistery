package com.dentistry.treatments.internal;

import com.dentistry.catalog.ServiceCatalog;
import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.scheduling.BookingStatus;
import com.dentistry.scheduling.VisitDirectory;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.RecordChanged;
import com.dentistry.shared.RecordType;
import com.dentistry.shared.web.ApiException;
import com.dentistry.treatments.PaidVisits;
import com.dentistry.treatments.TreatmentDirectory;
import com.dentistry.treatments.TreatmentInfo;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What was done in a visit. Every change first locks the visit ({@code getForChange}), and so does paying. So a
 * treatment can never slip in while somebody takes the money.
 */
@Service
class TreatmentService implements TreatmentDirectory {

    private final TreatmentRepository treatments;
    private final VisitDirectory visits;
    private final PaidVisits paidVisits;
    private final ServiceCatalog services;
    private final CurrentUserProvider currentUser;
    private final ClinicClock clock;
    private final TreatmentResponses responses;
    private final ApplicationEventPublisher events;

    TreatmentService(TreatmentRepository treatments, VisitDirectory visits, PaidVisits paidVisits,
                     ServiceCatalog services, CurrentUserProvider currentUser, ClinicClock clock,
                     TreatmentResponses responses, ApplicationEventPublisher events) {
        this.treatments = treatments;
        this.visits = visits;
        this.paidVisits = paidVisits;
        this.services = services;
        this.currentUser = currentUser;
        this.clock = clock;
        this.responses = responses;
        this.events = events;
    }

    @Transactional(readOnly = true)
    List<TreatmentResponse> listOf(long bookingId) {
        visits.get(bookingId);
        return responses.of(treatments.findByBookingIdInOrderById(List.of(bookingId)));
    }

    @Transactional
    TreatmentResponse add(long bookingId, TreatmentRequest req) {
        check(req);
        BookingStatus status = visits.getForChange(bookingId).status();
        if (status != BookingStatus.IN_TREATMENT && status != BookingStatus.COMPLETED) {
            throw ApiException.conflict("visit_not_started", "The visit hasn't started yet");
        }
        requireNotPaid(bookingId);
        var added = responses.of(treatments.save(
                new Treatment(bookingId, req, currentUser.current().id(), clock.instant())));
        keepHistory(bookingId, null, added);
        return added;
    }

    @Transactional
    TreatmentResponse update(long id, TreatmentRequest req) {
        check(req);
        Treatment treatment = loadForChange(id);
        if (treatment.wouldChangeTheReceipt(req)) requireNotPaid(treatment.getBookingId());
        TreatmentResponse before = responses.of(treatment);
        treatment.change(req);
        TreatmentResponse after = responses.of(treatment);
        keepHistory(treatment.getBookingId(), before, after);
        return after;
    }

    /** The change history keeps what it was. */
    @Transactional
    void remove(long id) {
        Treatment treatment = loadForChange(id);
        requireNotPaid(treatment.getBookingId());
        TreatmentResponse before = responses.of(treatment);
        treatments.delete(treatment);
        keepHistory(treatment.getBookingId(), before, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TreatmentInfo> ofVisit(long bookingId) {
        return treatments.findByBookingIdInOrderById(List.of(bookingId)).stream().map(Treatment::toInfo).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> countByService(Collection<Long> bookingIds) {
        return treatments.findByBookingIdInOrderById(bookingIds).stream()
                .collect(Collectors.groupingBy(Treatment::getServiceId, Collectors.counting()));
    }

    private void check(TreatmentRequest req) {
        services.get(req.serviceId());
        Tooth.check(req.tooth());
    }

    /** First locks the visit and only then reads the treatment, so we don't decide on something that just changed. */
    private Treatment loadForChange(long id) {
        long bookingId = treatments.findBookingId(id).orElseThrow(TreatmentService::notFound);
        visits.getForChange(bookingId);
        return treatments.findById(id).orElseThrow(TreatmentService::notFound);
    }

    /** What is paid can't change any more. First the receipt has to be cancelled. */
    private void requireNotPaid(long bookingId) {
        if (!paidVisits.paidReceipts(List.of(bookingId)).isEmpty()) {
            throw ApiException.conflict("visit_paid", "This visit is already paid");
        }
    }

    /** Belongs to the visit, not to the treatment, so a removed one can still be found. */
    private void keepHistory(long bookingId, TreatmentResponse before, TreatmentResponse after) {
        var which = new HashMap<String, Object>();
        if (before != null) {
            which.put("service", before.service());
            which.put("tooth", before.tooth());
        }
        events.publishEvent(new RecordChanged(RecordType.VISIT, bookingId, currentUser.current().id(), before, after, which));
    }

    private static ApiException notFound() {
        return ApiException.notFound("Treatment");
    }
}
