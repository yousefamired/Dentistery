package com.dentistry.scheduling.internal;

import com.dentistry.catalog.ServiceCatalog;
import com.dentistry.identity.UserDirectory;
import com.dentistry.patients.PatientDirectory;
import com.dentistry.scheduling.BookingAccepted;
import com.dentistry.scheduling.BookingPending;
import com.dentistry.scheduling.BookingRejected;
import com.dentistry.scheduling.BookingStatus;
import com.dentistry.settings.ClinicClock;
import com.dentistry.settings.ClinicSettingsProvider;
import com.dentistry.shared.Violations;
import com.dentistry.shared.web.ApiException;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Booking, moving, answering and cancelling. */
@Service
class BookingService {

    private final BookingRepository bookings;
    private final WorkingHours workingHours;
    private final DentistPreferencesRepository preferences;
    private final PatientDirectory patients;
    private final ServiceCatalog services;
    private final UserDirectory users;
    private final ClinicSettingsProvider settings;
    private final ClinicClock clock;
    private final BookingRights rights;
    private final BookingResponses responses;
    private final ApplicationEventPublisher events;

    BookingService(BookingRepository bookings, WorkingHours workingHours, DentistPreferencesRepository preferences,
                   PatientDirectory patients, ServiceCatalog services, UserDirectory users,
                   ClinicSettingsProvider settings, ClinicClock clock, BookingRights rights,
                   BookingResponses responses, ApplicationEventPublisher events) {
        this.bookings = bookings;
        this.workingHours = workingHours;
        this.preferences = preferences;
        this.patients = patients;
        this.services = services;
        this.users = users;
        this.settings = settings;
        this.clock = clock;
        this.rights = rights;
        this.responses = responses;
        this.events = events;
    }

    @Transactional(readOnly = true)
    BookingResponse open(long id) {
        return responses.of(bookings.findById(id).orElseThrow(BookingService::notFound));
    }

    /** Bookings that need somebody: no answer yet, or a new time. A dentist sees their own. */
    @Transactional(readOnly = true)
    List<BookingResponse> waiting() {
        Long dentistId = rights.handlesAllDentists() ? null : rights.me().id();
        return responses.of(bookings.findWithStatus(
                List.of(BookingStatus.PENDING, BookingStatus.NEEDS_RESCHEDULING), dentistId));
    }

    @Transactional
    BookingResponse book(BookingRequest req) {
        rights.requireBookingsOf(req.dentistId());
        checkCanBeBooked(req.patientId(), req.dentistId(), req.serviceId());
        bookings.lockDentist(req.dentistId());
        checkTime(req.dentistId(), req.start(), req.minutes());

        // A dentist who books for themselves has already agreed.
        boolean sure = rights.me().id() == req.dentistId() || preferences.isAutoAccept(req.dentistId());
        requireFree(req.dentistId(), req.patientId(), req.start(), req.minutes(), null);
        Booking booking = save(new Booking(req.patientId(), req.dentistId(), req.serviceId(), req.start(), req.minutes(),
                sure ? BookingStatus.CONFIRMED : BookingStatus.PENDING, rights.me().id(), clock.instant()));
        if (!sure) events.publishEvent(new BookingPending(booking.toInfo()));
        return responses.of(booking);
    }

    /** The patient stands at the desk: no question to the dentist, and no look at the working hours. */
    @Transactional
    BookingResponse walkIn(WalkInRequest req) {
        rights.requireBookingsOf(req.dentistId());
        checkCanBeBooked(req.patientId(), req.dentistId(), req.serviceId());
        bookings.lockDentist(req.dentistId());
        LocalDateTime now = clock.now();
        requireFree(req.dentistId(), req.patientId(), now, req.minutes(), null);
        return responses.of(save(new Booking(req.patientId(), req.dentistId(), req.serviceId(), now, req.minutes(),
                BookingStatus.ARRIVED, rights.me().id(), clock.instant())));
    }

    @Transactional
    BookingResponse move(long id, MoveRequest req) {
        long dentistId = dentistOf(id);
        rights.requireBookingsOf(dentistId);
        bookings.lockDentist(dentistId);
        Booking booking = load(id);
        booking.requireMovable();
        checkTime(dentistId, req.start(), req.minutes());
        // Before moveTo: Hibernate saves changed objects before it asks the database anything.
        requireFree(dentistId, booking.getPatientId(), req.start(), req.minutes(), id);
        booking.moveTo(req.start(), req.minutes());
        return responses.of(save(booking));
    }

    @Transactional
    BookingResponse accept(long id) {
        rights.requireAnswerOf(dentistOf(id));
        Booking booking = load(id);
        booking.accept();
        events.publishEvent(new BookingAccepted(booking.toInfo()));
        return responses.of(booking);
    }

    @Transactional
    BookingResponse reject(long id) {
        rights.requireAnswerOf(dentistOf(id));
        Booking booking = load(id);
        booking.reject();
        events.publishEvent(new BookingRejected(booking.toInfo()));
        return responses.of(booking);
    }

    @Transactional
    BookingResponse cancel(long id) {
        rights.requireBookingsOf(dentistOf(id));
        Booking booking = load(id);
        booking.cancel(clock.now(), settings.current().lateCancellationHours());
        return responses.of(booking);
    }

    private void checkCanBeBooked(long patientId, long dentistId, long serviceId) {
        patients.get(patientId);
        if (!services.get(serviceId).active()) throw ApiException.invalid("This service is not offered any more");
        if (!users.get(dentistId).canBeBooked()) throw ApiException.invalid("This person can't be booked");
    }

    private void checkTime(long dentistId, LocalDateTime start, int minutes) {
        if (start.isBefore(clock.now())) throw ApiException.badRequest("time_passed", "This time has passed");
        var hours = workingHours.of(dentistId, start.toLocalDate()).on(start.toLocalDate());
        if (!hours.fit(start.toLocalTime(), minutes)) {
            throw ApiException.conflict("outside_hours", "The dentist doesn't work at this time");
        }
    }

    /** @param self the booking that is being moved, whose own time counts as free. Null for a new one. */
    private void requireFree(long dentistId, long patientId, LocalDateTime from, int minutes, Long self) {
        bookings.lockPatient(patientId);
        LocalDateTime until = from.plusMinutes(minutes);
        if (!bookings.findHoldingDentist(dentistId, from, until, self).isEmpty()) throw slotUnavailable();
        if (!bookings.findHoldingPatient(patientId, from, until, self).isEmpty()) throw patientBusy();
    }

    /** The database checks once more that the time is free. Its constraints also stop code that forgot to lock or ask. */
    private Booking save(Booking booking) {
        try {
            return bookings.saveAndFlush(booking);
        } catch (DataIntegrityViolationException e) {
            if (Violations.isOf(e, "ex_booking_dentist_time")) throw slotUnavailable();
            if (Violations.isOf(e, "ex_booking_patient_time")) throw patientBusy();
            throw e;
        }
    }

    private long dentistOf(long id) {
        return bookings.findDentistId(id).orElseThrow(BookingService::notFound);
    }

    private Booking load(long id) {
        return bookings.findForUpdate(id).orElseThrow(BookingService::notFound);
    }

    static ApiException notFound() {
        return ApiException.notFound("Booking");
    }

    private static ApiException slotUnavailable() {
        return ApiException.conflict("slot_unavailable", "This time is no longer free");
    }

    private static ApiException patientBusy() {
        return ApiException.conflict("patient_busy", "The patient has another booking at the same time");
    }
}
