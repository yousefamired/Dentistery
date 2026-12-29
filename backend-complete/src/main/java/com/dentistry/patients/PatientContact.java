package com.dentistry.patients;

/** Who a patient is and how to reach them. */
public record PatientContact(long id, String fullName, String phone) {}
