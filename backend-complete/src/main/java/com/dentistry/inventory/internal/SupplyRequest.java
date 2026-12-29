package com.dentistry.inventory.internal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * {@code quantity} only counts when a supply is added (0 when it is missing). Later the stock changes through "use"
 * and "restock", so every change leaves a trace.
 */
record SupplyRequest(@NotBlank @Size(max = 120) String name,
                     @NotBlank @Size(max = 40) String unit,
                     @NotNull @DecimalMin("0") @DecimalMax("1000000") @Digits(integer = 9, fraction = 10) BigDecimal lowStockLimit,
                     @NotNull Boolean active,
                     @DecimalMin("0") @DecimalMax("1000000") @Digits(integer = 9, fraction = 10) BigDecimal quantity) {}
