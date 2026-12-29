package com.dentistry.scheduling;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/** Public API of the scheduling module, for modules that add something to a visit or count visits. */
public interface VisitDirectory {

    /** @throws com.dentistry.shared.web.ApiException 404 if there is no such booking */
    VisitInfo get(long bookingId);

    /**
     * Same, but until your transaction ends nobody else can change this visit or anything that also asks for it this
     * way. So a treatment can't be added in the same moment in which the visit is being paid.
     */
    VisitInfo getForChange(long bookingId);

    /** Newest first. */
    List<VisitInfo> ofPatient(long patientId);

    /** All bookings planned for these days (both included), whatever became of them. */
    List<VisitInfo> ofDentist(long dentistId, LocalDate from, LocalDate to);

    /** Finished visits planned for this day or later, newest first. */
    List<VisitInfo> completedSince(LocalDate day);

    /** Which of these patients already had a finished visit before this day, with any dentist. */
    Set<Long> treatedBefore(LocalDate day, Collection<Long> patientIds);
}
