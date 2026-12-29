package com.dentistry.catalog.internal;

import com.dentistry.catalog.ServiceCatalog;
import com.dentistry.catalog.ServiceInfo;
import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.shared.RecordChanged;
import com.dentistry.shared.RecordType;
import com.dentistry.shared.web.ApiException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A service is never deleted, only made inactive: old visits and receipts still need its name. */
@Service
@Transactional(readOnly = true)
class CatalogService implements ServiceCatalog {

    private final CatalogItemRepository items;
    private final CurrentUserProvider currentUser;
    private final ApplicationEventPublisher events;

    CatalogService(CatalogItemRepository items, CurrentUserProvider currentUser, ApplicationEventPublisher events) {
        this.items = items;
        this.currentUser = currentUser;
        this.events = events;
    }

    List<ServiceInfo> list() {
        return items.findAll(Sort.by("id")).stream().map(CatalogItem::toInfo).toList();
    }

    @Transactional
    ServiceInfo add(CatalogItemRequest req) {
        ServiceInfo added = items.save(new CatalogItem(req)).toInfo();
        keepHistory(null, added);
        return added;
    }

    @Transactional
    ServiceInfo update(long id, CatalogItemRequest req) {
        CatalogItem item = items.findForUpdate(id).orElseThrow(CatalogService::notFound);
        ServiceInfo before = item.toInfo();
        item.change(req);
        keepHistory(before, item.toInfo());
        return item.toInfo();
    }

    @Override
    public ServiceInfo get(long serviceId) {
        return load(serviceId).toInfo();
    }

    @Override
    public Map<Long, ServiceInfo> byIds(Collection<Long> serviceIds) {
        return items.findAllById(Set.copyOf(serviceIds)).stream().map(CatalogItem::toInfo)
                .collect(Collectors.toMap(ServiceInfo::id, Function.identity()));
    }

    private CatalogItem load(long id) {
        return items.findById(id).orElseThrow(CatalogService::notFound);
    }

    private static ApiException notFound() {
        return ApiException.notFound("Service");
    }

    private void keepHistory(ServiceInfo before, ServiceInfo after) {
        events.publishEvent(new RecordChanged(RecordType.SERVICE, after.id(), currentUser.current().id(), before, after));
    }
}
