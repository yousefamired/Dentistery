package com.dentistry.billing.internal;

import java.time.LocalDateTime;

/** A finished visit that nobody has paid for yet. */
record ToCollectResponse(long bookingId, String patientName, String dentistName, LocalDateTime start) {}
