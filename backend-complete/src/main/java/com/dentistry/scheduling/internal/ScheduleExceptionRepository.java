package com.dentistry.scheduling.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface ScheduleExceptionRepository extends JpaRepository<ScheduleException, Long> {

    List<ScheduleException> findByUserIdAndDateGreaterThanEqual(long userId, LocalDate from);

    Optional<ScheduleException> findByUserIdAndDate(long userId, LocalDate date);
}
