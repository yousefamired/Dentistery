package com.dentistry.shared;

import java.sql.SQLException;
import org.springframework.dao.DataIntegrityViolationException;

/** Finds out which rule of the database was broken. */
public final class Violations {

    /** PostgreSQL's own number for "this already exists". */
    private static final String UNIQUE_VIOLATION = "23505";

    /** All its numbers that start with 22 mean: this value can't be stored, such as an invisible zero character. */
    private static final String BAD_VALUE = "22";

    private Violations() {}

    /** By the name we gave the constraint in the migration. */
    public static boolean isOf(DataIntegrityViolationException e, String constraint) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.contains(constraint);
    }

    public static boolean isDuplicate(DataIntegrityViolationException e) {
        return stateOf(e).equals(UNIQUE_VIOLATION);
    }

    public static boolean isBadValue(DataIntegrityViolationException e) {
        return stateOf(e).startsWith(BAD_VALUE);
    }

    private static String stateOf(DataIntegrityViolationException e) {
        return e.getMostSpecificCause() instanceof SQLException sql && sql.getSQLState() != null ? sql.getSQLState() : "";
    }
}
