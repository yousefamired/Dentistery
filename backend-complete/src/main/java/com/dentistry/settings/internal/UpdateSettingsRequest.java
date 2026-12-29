package com.dentistry.settings.internal;

import com.dentistry.identity.Language;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Limits are sensible ranges that stop typos, not business rules. {@code timeZone} may be missing: then it stays. */
record UpdateSettingsRequest(
        @NotBlank @Size(max = 120) String clinicName,
        @NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
        @NotNull Language defaultLanguage,
        @NotNull @DecimalMin("1.00") @DecimalMax("5.00") @Digits(integer = 1, fraction = 2) BigDecimal overtimeMultiplier,
        @Min(0) @Max(72) int pendingTooLongHours,
        @Min(0) @Max(72) int lateCancellationHours,
        @Size(max = 60) String timeZone) {}
