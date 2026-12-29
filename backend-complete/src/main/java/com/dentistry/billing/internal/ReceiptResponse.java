package com.dentistry.billing.internal;

import com.dentistry.catalog.ServiceName;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** All sums come from here. The screen never works out money itself. */
record ReceiptResponse(long id, String number, long bookingId, long patientId, String patientName, String dentistName,
                       ReceiptStatus status, List<Line> lines, DiscountType discountType, BigDecimal discountValue,
                       BigDecimal taxRatePercent, BigDecimal subtotal, BigDecimal discountAmount, BigDecimal taxAmount,
                       BigDecimal total, PaymentMethod method, Long issuedById, String issuedByName, Instant issuedAt,
                       String cancelReason) {

    /** The usual price and who changed it are left out completely for people who may not see the clinic's money. */
    record Line(long id, ServiceName service, String tooth, BigDecimal price,
                @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal defaultPrice,
                @JsonInclude(JsonInclude.Include.NON_NULL) String priceChangedByName) {}
}
