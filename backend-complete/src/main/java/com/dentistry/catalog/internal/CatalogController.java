package com.dentistry.catalog.internal;

import com.dentistry.catalog.ServiceInfo;
import com.dentistry.identity.Access;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/services")
class CatalogController {

    private final CatalogService service;

    CatalogController(CatalogService service) {
        this.service = service;
    }

    /** Also the inactive ones: the screens leave them out where they can't be chosen. */
    @GetMapping
    List<ServiceInfo> list() {
        return service.list();
    }

    @PostMapping
    @PreAuthorize(Access.PRICE_LIST)
    @ResponseStatus(HttpStatus.CREATED)
    ServiceInfo add(@Valid @RequestBody CatalogItemRequest req) {
        return service.add(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize(Access.PRICE_LIST)
    ServiceInfo update(@PathVariable long id, @Valid @RequestBody CatalogItemRequest req) {
        return service.update(id, req);
    }
}
