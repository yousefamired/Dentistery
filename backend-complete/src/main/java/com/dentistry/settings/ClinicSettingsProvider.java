package com.dentistry.settings;

/** Public API of the settings module: the settings as they are now. */
public interface ClinicSettingsProvider {

    ClinicSettingsView current();
}
