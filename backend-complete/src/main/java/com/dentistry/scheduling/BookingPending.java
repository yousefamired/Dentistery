package com.dentistry.scheduling;

/** A booking waits for the dentist's answer. */
public record BookingPending(VisitInfo booking) {}
