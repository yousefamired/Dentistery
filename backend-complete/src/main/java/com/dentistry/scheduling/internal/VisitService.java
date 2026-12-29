package com.dentistry.scheduling.internal;

import com.dentistry.scheduling.VisitDirectory;
import com.dentistry.scheduling.VisitInfo;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.web.ApiException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The steps of a visit: arrived, started, finished, or didn't come. */
@Service
@Transactional(readOnly = true)
class VisitService implements VisitDirectory {

    private final BookingRepository bookings;
    private final ClinicClock clock;
    private final BookingResponses responses;

    VisitService(BookingRepository bookings, ClinicClock clock, BookingResponses responses) {
        this.bookings = bookings;
        this.clock = clock;
        this.responses = responses;
    }

    @Transactional
    BookingResponse arrive(long id) {
        return step(id, b -> b.arrive(clock.now()));
    }

    @Transactional
    BookingResponse noShow(long id) {
        return step(id, b -> b.noShow(clock.now()));
    }

    /** A dentist treats one patient at a time. The lock is there for two people who press "start" together. */
    @Transactional
    BookingResponse start(long id) {
        long dentistId = bookings.findDentistId(id).orElseThrow(BookingService::notFound);
        bookings.lockDentist(dentistId);
        if (bookings.countOthersInTreatment(dentistId, id) > 0) {
            throw ApiException.conflict("dentist_busy", "The dentist is still with another patient");
        }
        return step(id, b -> b.start(clock.instant()));
    }

    @Transactional
    BookingResponse complete(long id) {
        return step(id, b -> b.complete(endOf(b)));
    }

    /** Visits of earlier days that are still "in treatment", because nobody pressed "finish". */
    List<BookingResponse> unfinished() {
        return responses.of(bookings.findUnfinished(clock.today().atStartOfDay()));
    }

    /** Finished on a later day means somebody forgot. Nobody knows the real end, so the planned one is used. */
    private Instant endOf(Booking b) {
        Instant now = clock.instant();
        boolean forgotten = b.getStartAt().toLocalDate().isBefore(clock.today());
        Instant planned = clock.instantOf(b.plannedEnd());
        return forgotten && planned.isBefore(now) ? planned : now;
    }

    private BookingResponse step(long id, Consumer<Booking> step) {
        Booking booking = bookings.findForUpdate(id).orElseThrow(BookingService::notFound);
        step.accept(booking);
        return responses.of(booking);
    }

    // ----- VisitDirectory -----

    @Override
    public VisitInfo get(long bookingId) {
        return bookings.findById(bookingId).map(Booking::toInfo).orElseThrow(BookingService::notFound);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public VisitInfo getForChange(long bookingId) {
        return bookings.findForUpdate(bookingId).map(Booking::toInfo).orElseThrow(BookingService::notFound);
    }

    @Override
    public List<VisitInfo> ofPatient(long patientId) {
        return infos(bookings.findByPatientIdOrderByStartAtDescIdDesc(patientId));
    }

    @Override
    public List<VisitInfo> ofDentist(long dentistId, LocalDate from, LocalDate to) {
        return infos(bookings.findPlanned(from.atStartOfDay(), to.plusDays(1).atStartOfDay(), dentistId));
    }

    @Override
    public List<VisitInfo> completedSince(LocalDate day) {
        return infos(bookings.findCompletedSince(day.atStartOfDay()));
    }

    @Override
    public Set<Long> treatedBefore(LocalDate day, Collection<Long> patientIds) {
        return bookings.findPatientsTreatedBefore(day.atStartOfDay(), patientIds);
    }

    private static List<VisitInfo> infos(List<Booking> bookings) {
        return bookings.stream().map(Booking::toInfo).toList();
    }
}
