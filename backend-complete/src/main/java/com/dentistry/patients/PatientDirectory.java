package com.dentistry.patients;

import java.util.Collection;
import java.util.Map;

/** Public API of the patients module: names and phone numbers, by id. */
public interface PatientDirectory {

    /** @throws com.dentistry.shared.web.ApiException 404 if there is no such patient */
    PatientContact get(long patientId);

    /** For a list: one question to the database instead of one per row. */
    Map<Long, PatientContact> byIds(Collection<Long> patientIds);
}
