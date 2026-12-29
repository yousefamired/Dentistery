package com.dentistry.scheduling;

/** The dentist's hours changed, and this booking needs a new time. */
public record NeedsRescheduling(VisitInfo booking) {}
