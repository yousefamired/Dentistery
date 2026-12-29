package com.dentistry.inventory;

import java.math.BigDecimal;

/** A supply just dropped below its limit. Not repeated while it stays there. */
public record LowStock(String item, BigDecimal quantity, String unit) {}
