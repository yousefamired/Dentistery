package com.dentistry.catalog.internal;

import com.dentistry.catalog.ServiceInfo;
import com.dentistry.shared.Money;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** A service the clinic offers. Not named Service, because Spring already uses that word. */
@Entity
@Table(name = "catalog_item")
class CatalogItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String nameAr;
    private String nameEn;
    private BigDecimal defaultPrice;
    private int defaultMinutes;
    private boolean active;

    protected CatalogItem() {} // for JPA

    CatalogItem(CatalogItemRequest req) {
        change(req);
    }

    final void change(CatalogItemRequest req) {
        nameAr = req.nameAr().strip();
        nameEn = req.nameEn().strip();
        defaultPrice = Money.round(req.defaultPrice());
        defaultMinutes = req.defaultMinutes();
        active = req.active();
    }

    Long getId() {
        return id;
    }

    ServiceInfo toInfo() {
        return new ServiceInfo(id, nameAr, nameEn, defaultPrice, defaultMinutes, active);
    }
}
