package com.dentistry.treatments.internal;

import static java.util.stream.Collectors.groupingBy;

import com.dentistry.identity.UserDirectory;
import com.dentistry.patients.PatientDirectory;
import com.dentistry.scheduling.VisitDirectory;
import com.dentistry.scheduling.VisitInfo;
import com.dentistry.treatments.PaidVisits;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The whole story of a patient: every visit, newest first, joined with what was done and by whom. */
@Service
class HistoryService {

    private final PatientDirectory patients;
    private final VisitDirectory visits;
    private final TreatmentRepository treatments;
    private final PaidVisits paidVisits;
    private final UserDirectory users;
    private final TreatmentResponses responses;

    HistoryService(PatientDirectory patients, VisitDirectory visits, TreatmentRepository treatments,
                   PaidVisits paidVisits, UserDirectory users, TreatmentResponses responses) {
        this.patients = patients;
        this.visits = visits;
        this.treatments = treatments;
        this.paidVisits = paidVisits;
        this.users = users;
        this.responses = responses;
    }

    @Transactional(readOnly = true)
    List<HistoryVisitResponse> ofPatient(long patientId) {
        patients.get(patientId);
        List<VisitInfo> all = visits.ofPatient(patientId);
        List<Long> ids = all.stream().map(VisitInfo::bookingId).toList();
        var done = responses.of(treatments.findByBookingIdInOrderById(ids)).stream()
                .collect(groupingBy(TreatmentResponse::bookingId));
        var receipts = paidVisits.paidReceipts(ids);
        var name = users.namesOf(all.stream().map(VisitInfo::dentistId).toList());
        return all.stream()
                .map(v -> new HistoryVisitResponse(v.bookingId(), v.start(), v.status(), v.lateCancellation(),
                        name.get(v.dentistId()), done.getOrDefault(v.bookingId(), List.of()), receipts.get(v.bookingId())))
                .toList();
    }
}
