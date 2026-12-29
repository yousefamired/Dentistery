package com.dentistry.expenses.internal;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface RecurringExpenseRepository extends JpaRepository<RecurringExpense, Long> {

    /** Locks the row, so the change history is right even when two people save at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from RecurringExpense e where e.id = :id")
    Optional<RecurringExpense> findForUpdate(long id);
}
