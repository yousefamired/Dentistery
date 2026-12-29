package com.dentistry.billing.internal;

import java.math.BigDecimal;

record ReceiptSums(BigDecimal subtotal, BigDecimal discountAmount, BigDecimal taxAmount, BigDecimal total) {}
