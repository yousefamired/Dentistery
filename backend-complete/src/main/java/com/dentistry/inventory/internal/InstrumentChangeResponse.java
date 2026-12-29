package com.dentistry.inventory.internal;

import java.time.Instant;

record InstrumentChangeResponse(long id, InstrumentStatus status, String byName, Instant at) {}
