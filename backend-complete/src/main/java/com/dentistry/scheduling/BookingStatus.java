package com.dentistry.scheduling;

/** Where a booking is on its way, from docs/architecture/05-states.md. */
public enum BookingStatus {
    /** Waits for the dentist's answer. It already holds its time. */
    PENDING,
    CONFIRMED,
    REJECTED,
    /** The patient is in the waiting room. */
    ARRIVED,
    IN_TREATMENT,
    COMPLETED,
    NO_SHOW,
    CANCELLED,
    /** The dentist's hours changed, and it doesn't fit any more. */
    NEEDS_RESCHEDULING;

    /** While a booking is in one of these, nobody else can have its time. */
    public boolean holdsTime() {
        return this == PENDING || this == CONFIRMED || this == ARRIVED || this == IN_TREATMENT;
    }
}
