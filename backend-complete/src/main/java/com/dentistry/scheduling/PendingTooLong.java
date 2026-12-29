package com.dentistry.scheduling;

/** The start comes near, and the dentist has still not answered. */
public record PendingTooLong(VisitInfo booking) {}
