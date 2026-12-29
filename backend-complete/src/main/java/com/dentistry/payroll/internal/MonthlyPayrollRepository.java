package com.dentistry.payroll.internal;

import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface MonthlyPayrollRepository extends JpaRepository<MonthlyPayroll, Long> {

    List<MonthlyPayroll> findByMonthOrderById(YearMonth month);

    Optional<MonthlyPayroll> findByUserIdAndMonth(long userId, YearMonth month);

    List<MonthlyPayroll> findByUserIdAndMonthGreaterThanEqual(long userId, YearMonth month);
}
