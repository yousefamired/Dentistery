package com.dentistry.settings;

import com.dentistry.identity.Language;
import java.math.BigDecimal;

/** Read-only copy of the clinic settings, for any module that needs them. */
public record ClinicSettingsView(String clinicName, String currency, Language defaultLanguage,
                                 BigDecimal overtimeMultiplier, int pendingTooLongHours,
                                 int lateCancellationHours, String timeZone, boolean hasLogo) {}
