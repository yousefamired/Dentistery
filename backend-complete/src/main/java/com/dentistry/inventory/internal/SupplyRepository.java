package com.dentistry.inventory.internal;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface SupplyRepository extends JpaRepository<Supply, Long> {

    /** Locks the row, so two people who use the last box at the same time can't both have it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Supply s where s.id = :id")
    Optional<Supply> findForUpdate(long id);
}
