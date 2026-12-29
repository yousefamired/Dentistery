package com.dentistry.treatments.internal;

import com.dentistry.scheduling.BookingStatus;
import com.dentistry.treatments.PaidReceipt;
import java.time.LocalDateTime;
import java.util.List;

/** One booking in the patient's file, with what was done. {@code receipt} is the paid one, or null. */
record HistoryVisitResponse(long bookingId, LocalDateTime start, BookingStatus status, boolean lateCancellation,
                            String dentistName, List<TreatmentResponse> treatments, PaidReceipt receipt) {}
