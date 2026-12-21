package com.dentistry.settings;

/** Public API of the settings module (used by scheduling, payroll... in later stages). */
public interface ClinicSettingsProvider {

    ClinicSettingsView current();
}
