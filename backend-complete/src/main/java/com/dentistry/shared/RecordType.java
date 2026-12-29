package com.dentistry.shared;

/** Kinds of records that keep a change history. VISIT holds the treatments of one visit, so a removed one can still be found. */
public enum RecordType {
    SETTINGS,
    SERVICE,
    VISIT,
    PLAN,
    RECEIPT,
    SUPPLY,
    SALARY_TERMS,
    PAYROLL,
    EXPENSE,
    RECURRING_EXPENSE
}
