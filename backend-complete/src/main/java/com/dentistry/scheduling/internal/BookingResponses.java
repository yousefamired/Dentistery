package com.dentistry.scheduling.internal;

import com.dentistry.catalog.ServiceCatalog;
import com.dentistry.identity.UserDirectory;
import com.dentistry.patients.PatientDirectory;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Adds the names to bookings. A list asks each module once, however many bookings are in it. */
@Component
class BookingResponses {

    private final PatientDirectory patients;
    private final UserDirectory users;
    private final ServiceCatalog services;

    BookingResponses(PatientDirectory patients, UserDirectory users, ServiceCatalog services) {
        this.patients = patients;
        this.users = users;
        this.services = services;
    }

    BookingResponse of(Booking booking) {
        return of(List.of(booking)).getFirst();
    }

    List<BookingResponse> of(List<Booking> bookings) {
        var patient = patients.byIds(ids(bookings, Booking::getPatientId));
        var service = services.byIds(ids(bookings, Booking::getServiceId));
        var name = users.namesOf(bookings.stream()
                .flatMap(b -> Stream.of(b.getDentistId(), b.getCreatedBy())).distinct().toList());
        return bookings.stream().map(b -> {
            var p = patient.get(b.getPatientId());
            return new BookingResponse(b.getId(), p.id(), p.fullName(), p.phone(), b.getDentistId(),
                    name.get(b.getDentistId()), b.getServiceId(), service.get(b.getServiceId()).name(), b.getStartAt(),
                    b.getPlannedMinutes(), b.getStatus(), b.getActualStart(), b.getActualEnd(), b.isLateCancellation(),
                    name.get(b.getCreatedBy()));
        }).toList();
    }

    private static List<Long> ids(List<Booking> bookings, Function<Booking, Long> id) {
        return bookings.stream().map(id).distinct().toList();
    }
}
