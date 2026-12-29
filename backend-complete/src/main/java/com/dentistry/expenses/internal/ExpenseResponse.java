package com.dentistry.expenses.internal;

import java.math.BigDecimal;

/** {@code recurring}: it came from the list of monthly costs. */
record ExpenseResponse(long id, String name, BigDecimal amount, boolean recurring) {}
