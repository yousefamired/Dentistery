package com.dentistry.settings.internal;

import com.dentistry.identity.Language;
import com.dentistry.settings.ClinicSettingsView;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "clinic_settings")
class ClinicSettings {

    static final int SINGLE_ROW_ID = 1;

    @Id
    private Integer id;

    private String clinicName;
    private String currency;
    private Language defaultLanguage;

    @Column(precision = 4, scale = 2)
    private BigDecimal overtimeMultiplier;

    private int pendingTooLongHours;
    private int lateCancellationHours;
    private String timeZone;

    /** Set together with the picture itself, which only {@link LogoStore} reads: settings are loaded all the time, the picture rarely. */
    @Column(insertable = false, updatable = false)
    private String logoType;

    protected ClinicSettings() {} // for JPA

    void update(UpdateSettingsRequest req) {
        this.clinicName = req.clinicName().strip();
        this.currency = req.currency();
        this.defaultLanguage = req.defaultLanguage();
        this.overtimeMultiplier = req.overtimeMultiplier();
        this.pendingTooLongHours = req.pendingTooLongHours();
        this.lateCancellationHours = req.lateCancellationHours();
        if (req.timeZone() != null) this.timeZone = req.timeZone();
    }

    ClinicSettingsView toView() {
        return new ClinicSettingsView(clinicName, currency, defaultLanguage, overtimeMultiplier,
                pendingTooLongHours, lateCancellationHours, timeZone, logoType != null);
    }
}
