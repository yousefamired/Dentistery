package com.dentistry.treatments.internal;

import com.dentistry.catalog.ServiceName;

record TreatmentResponse(long id, long bookingId, long serviceId, ServiceName service, String tooth, String notes,
                         String recordedByName) {}
