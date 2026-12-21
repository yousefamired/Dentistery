package com.dentistry.identity.internal;

/** Thrown when a set of roles/permissions breaks the access rules (no role, or finance without dentist). */
class InvalidAccessException extends RuntimeException {
    InvalidAccessException(String message) {
        super(message);
    }
}
