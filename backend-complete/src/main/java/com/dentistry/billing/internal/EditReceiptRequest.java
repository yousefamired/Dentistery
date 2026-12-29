package com.dentistry.billing.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

record EditReceiptRequest(@NotNull List<@NotNull @Valid Line> lines,
                          @NotNull DiscountType discountType,
                          @NotNull @Digits(integer = 9, fraction = 10) BigDecimal discountValue,
                          @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 9, fraction = 10) BigDecimal taxRatePercent) {

    record Line(@NotNull Long id, @NotNull @DecimalMin("0") @DecimalMax("10000000") @Digits(integer = 9, fraction = 10) BigDecimal price) {}
}
