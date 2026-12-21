package com.dentistry.settings.internal;

import com.dentistry.settings.ClinicSettingsProvider;
import com.dentistry.settings.ClinicSettingsView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class SettingsService implements ClinicSettingsProvider {

    private final ClinicSettingsRepository repository;

    SettingsService(ClinicSettingsRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public ClinicSettingsView current() {
        return load().toView();
    }

    @Transactional
    ClinicSettingsView update(UpdateSettingsRequest req) {
        ClinicSettings settings = load();
        settings.update(req);
        return settings.toView();
    }

    /** The row is created by migration V3, so it always exists. */
    private ClinicSettings load() {
        return repository.findById(ClinicSettings.SINGLE_ROW_ID)
                .orElseThrow(() -> new IllegalStateException("clinic_settings row missing; check migration V3"));
    }
}
