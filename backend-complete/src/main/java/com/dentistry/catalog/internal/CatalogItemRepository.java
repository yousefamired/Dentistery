package com.dentistry.catalog.internal;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface CatalogItemRepository extends JpaRepository<CatalogItem, Long> {

    /** Locks the row, so the change history is right even when two people save at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from CatalogItem e where e.id = :id")
    Optional<CatalogItem> findForUpdate(long id);
}
