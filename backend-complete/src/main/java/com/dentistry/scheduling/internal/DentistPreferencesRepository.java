package com.dentistry.scheduling.internal;

import org.springframework.data.jpa.repository.JpaRepository;

interface DentistPreferencesRepository extends JpaRepository<DentistPreferences, Long> {

    /** Off until the dentist turns it on. */
    default boolean isAutoAccept(long dentistId) {
        return findById(dentistId).map(DentistPreferences::isAutoAccept).orElse(false);
    }
}
