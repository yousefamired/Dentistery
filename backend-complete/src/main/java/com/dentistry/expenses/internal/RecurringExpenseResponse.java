package com.dentistry.expenses.internal;

import java.math.BigDecimal;

record RecurringExpenseResponse(long id, String name, BigDecimal usualAmount, boolean active) {}
