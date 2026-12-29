package com.dentistry.treatments;

import java.util.Collection;
import java.util.Map;

/**
 * A question this module asks, and billing answers: which visits are paid?
 *
 * <p>Billing needs to know what was done, so it depends on treatments. If treatments also depended on billing, that
 * would be a circle, which ModularityTests refuses. So the interface lives here and billing implements it: the arrow
 * still points one way.
 */
public interface PaidVisits {

    /** The paid receipt of each of these visits, by booking id. Visits that are not paid are left out. */
    Map<Long, PaidReceipt> paidReceipts(Collection<Long> bookingIds);
}
