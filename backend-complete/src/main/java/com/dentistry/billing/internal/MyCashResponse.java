package com.dentistry.billing.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

record MyCashResponse(LocalDate date, BigDecimal cashTotal, BigDecimal cardTotal, List<Line> payments) {

    /** {@code cancelled}: the receipt was cancelled later, so this amount is not in the totals. */
    record Line(long receiptId, String receiptNumber, String patientName, BigDecimal amount, PaymentMethod method,
                Instant receivedAt, boolean cancelled) {}
}
