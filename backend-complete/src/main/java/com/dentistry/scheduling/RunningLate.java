package com.dentistry.scheduling;

import java.time.LocalDateTime;

/** A visit passed its planned end. {@code nextPatientId} and {@code nextStart} say who is waiting, or are null. */
public record RunningLate(VisitInfo booking, Long nextPatientId, LocalDateTime nextStart) {}
