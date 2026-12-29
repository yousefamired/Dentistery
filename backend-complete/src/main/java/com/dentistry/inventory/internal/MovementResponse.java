package com.dentistry.inventory.internal;

import java.math.BigDecimal;
import java.time.Instant;

/** {@code change} is negative when something was used. */
record MovementResponse(long id, BigDecimal change, String reason, String byName, Instant at) {}
