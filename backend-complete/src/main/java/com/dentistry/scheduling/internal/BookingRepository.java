package com.dentistry.scheduling.internal;

import com.dentistry.scheduling.BookingStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** "Until" and "before" are never included themselves, so one booking may start in the minute in which another ends. */
interface BookingRepository extends JpaRepository<Booking, Long> {

    /**
     * Lets only one person at a time plan for this dentist, until the transaction ends. Everything that checks "is
     * this time free?" or "is this within the hours?" and then saves takes this lock first. Otherwise the answer
     * could be old by the time it is used.
     *
     * <p>An advisory lock is a lock on a number instead of a row. PostgreSQL's function returns nothing, which
     * Hibernate can't read, so this counts its one empty row. Ignore the result.
     */
    @Query(value = "select count(*) from pg_advisory_xact_lock(:dentistId)", nativeQuery = true)
    long lockDentist(long dentistId);

    /**
     * The same for a patient, because two dentists may be booked for one patient in the same second. Always after
     * lockDentist: when everybody locks in the same order, two people never wait for each other. The minus keeps
     * patient 5 and dentist 5 apart, since a lock is only a number.
     */
    @Query(value = "select count(*) from pg_advisory_xact_lock(-:patientId)", nativeQuery = true)
    long lockPatient(long patientId);

    @Query("select b.dentistId from Booking b where b.id = :id")
    Optional<Long> findDentistId(long id);

    /** Locks the row, so two people who click at the same time are handled one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findForUpdate(long id);

    @Query("""
            select b from Booking b where b.startAt >= :from and b.startAt < :until
              and (:dentistId is null or b.dentistId = :dentistId) order by b.startAt, b.id""")
    List<Booking> findPlanned(LocalDateTime from, LocalDateTime until, Long dentistId);

    @Query("""
            select b from Booking b where b.dentistId = :dentistId
              and b.heldFrom < :until and b.heldUntil > :from and (:except is null or b.id <> :except)""")
    List<Booking> findHoldingDentist(long dentistId, LocalDateTime from, LocalDateTime until, Long except);

    @Query("""
            select b from Booking b where b.patientId = :patientId
              and b.heldFrom < :until and b.heldUntil > :from and (:except is null or b.id <> :except)""")
    List<Booking> findHoldingPatient(long patientId, LocalDateTime from, LocalDateTime until, Long except);

    @Query("""
            select b from Booking b where b.status in :statuses
              and (:dentistId is null or b.dentistId = :dentistId) order by b.startAt, b.id""")
    List<Booking> findWithStatus(Collection<BookingStatus> statuses, Long dentistId);

    @Query("""
            select b from Booking b where b.status = com.dentistry.scheduling.BookingStatus.IN_TREATMENT
              and b.startAt < :before order by b.startAt, b.id""")
    List<Booking> findUnfinished(LocalDateTime before);

    @Query("""
            select count(b) from Booking b where b.dentistId = :dentistId and b.id <> :self
              and b.status = com.dentistry.scheduling.BookingStatus.IN_TREATMENT""")
    long countOthersInTreatment(long dentistId, long self);

    /** Locked: a change of hours may mark them, while somebody else accepts or cancels one of them. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select b from Booking b where b.dentistId = :dentistId and b.startAt > :after
              and b.status in (com.dentistry.scheduling.BookingStatus.PENDING,
                               com.dentistry.scheduling.BookingStatus.CONFIRMED)
            order by b.startAt, b.id""")
    List<Booking> findUpcoming(long dentistId, LocalDateTime after);

    // ----- for BookingWatcher. Locked, because it changes them while people work. -----

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select b from Booking b where b.status = com.dentistry.scheduling.BookingStatus.IN_TREATMENT
              and b.lateWarnedAt is null and b.heldUntil < :now order by b.id""")
    List<Booking> findRunningLate(LocalDateTime now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select b from Booking b where b.status = com.dentistry.scheduling.BookingStatus.PENDING
              and b.pendingWarnedAt is null and b.startAt > :now and b.startAt <= :soon order by b.startAt, b.id""")
    List<Booking> findPendingTooLong(LocalDateTime now, LocalDateTime soon);

    // ----- for other modules, through VisitDirectory -----

    List<Booking> findByPatientIdOrderByStartAtDescIdDesc(long patientId);

    @Query("""
            select b from Booking b where b.status = com.dentistry.scheduling.BookingStatus.COMPLETED
              and b.startAt >= :from order by b.startAt desc, b.id desc""")
    List<Booking> findCompletedSince(LocalDateTime from);

    @Query("""
            select distinct b.patientId from Booking b where b.patientId in :patientIds and b.startAt < :before
              and b.status = com.dentistry.scheduling.BookingStatus.COMPLETED""")
    Set<Long> findPatientsTreatedBefore(LocalDateTime before, Collection<Long> patientIds);
}
