package com.dentistry.payroll.internal;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface SalaryTermsRepository extends JpaRepository<SalaryTerms, Long> {

    /**
     * Lets only one person at a time change the salary or the hours of this employee, until the transaction ends. The
     * 1 only keeps these locks apart from those of BookingRepository.lockDentist, which have one number.
     */
    @Query(value = "select count(*) from pg_advisory_xact_lock(1, cast(:userId as int))", nativeQuery = true)
    long lockEmployee(long userId);

    Optional<SalaryTerms> findFirstByUserIdOrderByEffectiveFromDesc(long userId);

    /** The terms that count on this day. */
    Optional<SalaryTerms> findFirstByUserIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(long userId, LocalDate day);

    Optional<SalaryTerms> findByUserIdAndEffectiveFrom(long userId, LocalDate effectiveFrom);
}
