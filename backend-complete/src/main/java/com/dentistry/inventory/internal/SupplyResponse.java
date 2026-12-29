package com.dentistry.inventory.internal;

import java.math.BigDecimal;

record SupplyResponse(long id, String name, String unit, BigDecimal quantity, BigDecimal lowStockLimit, boolean low,
                      boolean active) {}
