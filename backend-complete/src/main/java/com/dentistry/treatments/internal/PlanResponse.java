package com.dentistry.treatments.internal;

import java.time.Instant;

record PlanResponse(long id, String dentistName, String description, PlanStatus status, Instant createdAt) {}
