package com.dentistry.treatments;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Public API of the treatments module: what was done in visits. */
public interface TreatmentDirectory {

    /** In the order in which they were written down. */
    List<TreatmentInfo> ofVisit(long bookingId);

    /** How often each service was done in these visits, by service id. */
    Map<Long, Long> countByService(Collection<Long> bookingIds);
}
