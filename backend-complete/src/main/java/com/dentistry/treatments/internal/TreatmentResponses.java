package com.dentistry.treatments.internal;

import com.dentistry.catalog.ServiceCatalog;
import com.dentistry.identity.UserDirectory;
import java.util.List;
import org.springframework.stereotype.Component;

/** Adds the names to treatments. */
@Component
class TreatmentResponses {

    private final ServiceCatalog services;
    private final UserDirectory users;

    TreatmentResponses(ServiceCatalog services, UserDirectory users) {
        this.services = services;
        this.users = users;
    }

    TreatmentResponse of(Treatment treatment) {
        return of(List.of(treatment)).getFirst();
    }

    List<TreatmentResponse> of(List<Treatment> treatments) {
        var service = services.byIds(treatments.stream().map(Treatment::getServiceId).toList());
        var name = users.namesOf(treatments.stream().map(Treatment::getRecordedBy).toList());
        return treatments.stream()
                .map(t -> new TreatmentResponse(t.getId(), t.getBookingId(), t.getServiceId(),
                        service.get(t.getServiceId()).name(), t.getTooth(), t.getNotes(), name.get(t.getRecordedBy())))
                .toList();
    }
}
