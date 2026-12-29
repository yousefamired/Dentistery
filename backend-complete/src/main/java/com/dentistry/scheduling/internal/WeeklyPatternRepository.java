package com.dentistry.scheduling.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface WeeklyPatternRepository extends JpaRepository<WeeklyPattern, Long> {

    List<WeeklyPattern> findByUserId(long userId);

    Optional<WeeklyPattern> findByUserIdAndEffectiveFrom(long userId, LocalDate effectiveFrom);
}
