package com.dentistry.patients.internal;

import java.time.LocalDate;
import java.util.List;

/** The alerts come with every patient, so no screen can forget them. */
record PatientResponse(long id, String fullName, String phone, LocalDate birthDate, String notes, List<String> alerts) {}
