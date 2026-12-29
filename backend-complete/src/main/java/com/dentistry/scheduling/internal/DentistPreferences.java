package com.dentistry.scheduling.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "dentist_preferences")
class DentistPreferences {

    @Id
    private Long userId;

    /** True = a booking made by a receptionist is confirmed at once. */
    private boolean autoAccept;

    protected DentistPreferences() {} // for JPA

    DentistPreferences(long userId, boolean autoAccept) {
        this.userId = userId;
        this.autoAccept = autoAccept;
    }

    boolean isAutoAccept() {
        return autoAccept;
    }
}
