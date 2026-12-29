package com.dentistry.payroll.internal;

/** {@code terms} are the newest ones, or null until somebody sets the salary. */
record EmployeeTermsResponse(long userId, String fullName, TermsResponse terms) {}
