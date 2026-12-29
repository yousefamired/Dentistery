package com.dentistry.expenses.internal;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface MonthlyExpenseRepository extends JpaRepository<MonthlyExpense, Long> {

    List<MonthlyExpense> findByMonthOrderById(YearMonth month);

    /** Locks the row, so the change history is right even when two people save at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from MonthlyExpense e where e.id = :id")
    Optional<MonthlyExpense> findForUpdate(long id);

    /**
     * Gives every month up to this one its monthly costs. A month that already has a cost keeps it, because of the
     * unique constraint and "do nothing". So this can run as often as it likes, even twice at the same moment.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            insert into monthly_expense (month, name, amount, recurring_expense_id)
            select cast(m as date), r.name, r.usual_amount, r.id
            from recurring_expense r
            cross join lateral generate_series(r.filled_from, cast(:thisMonth as date), interval '1 month') m
            where r.active
            order by m, r.id
            on conflict (month, recurring_expense_id) do nothing""", nativeQuery = true)
    void fillMonths(LocalDate thisMonth);
}
