package com.dentistry.settings.internal;

import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.settings.ClinicSettingsProvider;
import com.dentistry.settings.ClinicSettingsView;
import com.dentistry.shared.RecordChanged;
import com.dentistry.shared.RecordType;
import com.dentistry.shared.web.ApiException;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class SettingsService implements ClinicSettingsProvider {

    private final ClinicSettingsRepository repository;
    private final LogoStore logos;
    private final CurrentUserProvider currentUser;
    private final ApplicationEventPublisher events;

    SettingsService(ClinicSettingsRepository repository, LogoStore logos, CurrentUserProvider currentUser,
                    ApplicationEventPublisher events) {
        this.repository = repository;
        this.logos = logos;
        this.currentUser = currentUser;
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true)
    public ClinicSettingsView current() {
        return load().toView();
    }

    @Transactional
    ClinicSettingsView update(UpdateSettingsRequest req) {
        requireTimeZone(req.timeZone());
        ClinicSettings settings = found(repository.findForUpdate(ClinicSettings.SINGLE_ROW_ID));
        ClinicSettingsView before = settings.toView();
        settings.update(req);
        ClinicSettingsView after = settings.toView();
        events.publishEvent(new RecordChanged(RecordType.SETTINGS, ClinicSettings.SINGLE_ROW_ID,
                currentUser.current().id(), before, after));
        return after;
    }

    @Transactional(readOnly = true)
    Logo logo() {
        return logos.load().orElseThrow(() -> ApiException.notFound("Logo"));
    }

    @Transactional
    void changeLogo(byte[] picture) {
        logos.save(Logo.of(picture));
    }

    /** Only names such as "Africa/Cairo". A fixed "+02:00" would be wrong every summer. */
    private static void requireTimeZone(String zone) {
        if (zone == null) return;
        try {
            if (ZoneId.getAvailableZoneIds().contains(ZoneId.of(zone).getId())) return;
        } catch (DateTimeException e) {
            // falls through to the refusal below
        }
        throw ApiException.invalid("Unknown time zone");
    }

    /** The row is created by migration V3, so it always exists. */
    private ClinicSettings load() {
        return found(repository.findById(ClinicSettings.SINGLE_ROW_ID));
    }

    private static ClinicSettings found(Optional<ClinicSettings> row) {
        return row.orElseThrow(() -> new IllegalStateException("clinic_settings row missing; check migration V3"));
    }
}
