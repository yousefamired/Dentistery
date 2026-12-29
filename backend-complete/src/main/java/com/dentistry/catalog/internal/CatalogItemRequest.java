package com.dentistry.catalog.internal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

record CatalogItemRequest(@NotBlank @Size(max = 120) String nameAr,
                          @NotBlank @Size(max = 120) String nameEn,
                          @NotNull @DecimalMin("0") @DecimalMax("10000000") @Digits(integer = 9, fraction = 10) BigDecimal defaultPrice,
                          @NotNull @Min(5) @Max(480) Integer defaultMinutes,
                          @NotNull Boolean active) {}
