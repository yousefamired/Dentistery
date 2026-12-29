package com.dentistry.reporting.internal;

import com.dentistry.catalog.ServiceName;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** {@code revenue} is left out completely for a dentist who may not see money. */
record ActivityResponse(YearMonth month, long completed, long cancelled, long noShow, int newPatients,
                        int returningPatients, List<Count> treatments,
                        @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal revenue) {

    record Count(ServiceName service, long count) {}
}
