package com.dentistry.treatments.internal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** {@code tooth} is empty when the work is not about one tooth, such as cleaning. */
record TreatmentRequest(@NotNull Long serviceId, String tooth, @Size(max = 2000) String notes) {

    TreatmentRequest {
        if (tooth != null && tooth.isBlank()) tooth = null;
        if (notes == null) notes = "";
    }
}
