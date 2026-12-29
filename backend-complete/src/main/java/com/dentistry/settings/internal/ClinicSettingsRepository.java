package com.dentistry.settings.internal;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ClinicSettingsRepository extends JpaRepository<ClinicSettings, Integer> {

    /** Locks the row, so the change history is right even when two people save at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from ClinicSettings e where e.id = :id")
    Optional<ClinicSettings> findForUpdate(int id);
}
