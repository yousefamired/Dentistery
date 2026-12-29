package com.dentistry.reporting.internal;

import static java.util.stream.Collectors.toSet;

import com.dentistry.billing.BillingReport;
import com.dentistry.catalog.ServiceCatalog;
import com.dentistry.identity.CurrentUser;
import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.identity.Permission;
import com.dentistry.scheduling.BookingStatus;
import com.dentistry.scheduling.VisitDirectory;
import com.dentistry.scheduling.VisitInfo;
import com.dentistry.shared.DateSpan;
import com.dentistry.treatments.TreatmentDirectory;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A dentist's own month. This module has no tables: it asks the others, so the numbers can't disagree. */
@Service
class ActivityService {

    private final VisitDirectory visits;
    private final TreatmentDirectory treatments;
    private final ServiceCatalog services;
    private final BillingReport billing;
    private final CurrentUserProvider currentUser;

    ActivityService(VisitDirectory visits, TreatmentDirectory treatments, ServiceCatalog services,
                    BillingReport billing, CurrentUserProvider currentUser) {
        this.visits = visits;
        this.treatments = treatments;
        this.services = services;
        this.billing = billing;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    ActivityResponse mine(YearMonth month) {
        CurrentUser me = currentUser.current();
        DateSpan days = DateSpan.of(month);
        List<VisitInfo> planned = visits.ofDentist(me.id(), days.from(), days.to());
        List<VisitInfo> completed = with(planned, BookingStatus.COMPLETED);

        var patients = completed.stream().map(VisitInfo::patientId).collect(toSet());
        int returning = visits.treatedBefore(days.from(), patients).size();
        return new ActivityResponse(month, completed.size(), with(planned, BookingStatus.CANCELLED).size(),
                with(planned, BookingStatus.NO_SHOW).size(), patients.size() - returning, returning,
                treatmentsOf(completed),
                me.hasPermission(Permission.FINANCE_VIEW) ? billing.incomeOfDentist(me.id(), month) : null);
    }

    /** What was done most comes first. */
    private List<ActivityResponse.Count> treatmentsOf(List<VisitInfo> completed) {
        Map<Long, Long> counts = treatments.countByService(completed.stream().map(VisitInfo::bookingId).toList());
        var service = services.byIds(counts.keySet());
        return counts.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue(Comparator.reverseOrder()).thenComparing(Map.Entry.comparingByKey()))
                .map(e -> new ActivityResponse.Count(service.get(e.getKey()).name(), e.getValue()))
                .toList();
    }

    private static List<VisitInfo> with(List<VisitInfo> visits, BookingStatus status) {
        return visits.stream().filter(v -> v.status() == status).toList();
    }
}
