package com.dentistry.inventory.internal;

import java.time.Instant;

record InstrumentResponse(long id, String name, InstrumentStatus status, String changedByName, Instant changedAt) {}
