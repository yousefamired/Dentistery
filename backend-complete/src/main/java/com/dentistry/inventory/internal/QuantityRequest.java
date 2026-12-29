package com.dentistry.inventory.internal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

record QuantityRequest(@NotNull @DecimalMin("0.01") @DecimalMax("1000000") @Digits(integer = 9, fraction = 10) BigDecimal quantity,
                       @Size(max = 200) String reason) {}
