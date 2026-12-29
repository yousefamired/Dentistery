package com.dentistry.catalog;

import java.math.BigDecimal;

/** One thing the clinic does, with its usual price and time. */
public record ServiceInfo(long id, String nameAr, String nameEn, BigDecimal defaultPrice, int defaultMinutes,
                          boolean active) {

    public ServiceName name() {
        return new ServiceName(nameAr, nameEn);
    }
}
