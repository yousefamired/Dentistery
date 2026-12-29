package com.dentistry.treatments.internal;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface TreatmentPlanRepository extends JpaRepository<TreatmentPlan, Long> {

    List<TreatmentPlan> findByPatientIdOrderByIdDesc(long patientId);

    /** Locks the row, so the change history is right even when two people save at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from TreatmentPlan e where e.id = :id")
    Optional<TreatmentPlan> findForUpdate(long id);
}
