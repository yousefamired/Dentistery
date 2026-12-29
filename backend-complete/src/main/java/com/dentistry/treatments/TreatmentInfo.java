package com.dentistry.treatments;

/** One thing that was done in a visit. {@code tooth} is an FDI number such as "36", or null. */
public record TreatmentInfo(long id, long bookingId, long serviceId, String tooth) {}
