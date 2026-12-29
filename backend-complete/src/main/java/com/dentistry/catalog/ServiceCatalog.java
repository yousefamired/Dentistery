package com.dentistry.catalog;

import java.util.Collection;
import java.util.Map;

/** Public API of the catalog module: names, prices and durations of the clinic's services. */
public interface ServiceCatalog {

    /** @throws com.dentistry.shared.web.ApiException 404 if there is no such service */
    ServiceInfo get(long serviceId);

    /** For a list: one question to the database instead of one per row. Also finds services that are not offered any more. */
    Map<Long, ServiceInfo> byIds(Collection<Long> serviceIds);
}
