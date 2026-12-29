package com.dentistry.shared.web;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * A business error that becomes an RFC 9457 problem response with a machine-readable {@code code}
 * (the frontend translates {@code errors.<code>}).
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final Map<String, Object> properties = new LinkedHashMap<>();

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    /** 400: the request itself makes no sense. */
    public static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    /** 400 with the general code, for values no screen of ours would send. */
    public static ApiException invalid(String message) {
        return badRequest("validation_failed", message);
    }

    /** 401: we don't know who this is. */
    public static ApiException notAuthenticated() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "not_authenticated", "Not logged in");
    }

    /** 403: we know who this is, and they may not do it. */
    public static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "forbidden", "Not allowed");
    }

    public static ApiException notFound(String what) {
        return new ApiException(HttpStatus.NOT_FOUND, "not_found", what + " not found");
    }

    /** 409: the request is fine, but not with how things are right now. */
    public static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    /** Adds an extra field to the problem response, e.g. {@code lockedUntil}. */
    public ApiException with(String name, Object value) {
        properties.put(name, value);
        return this;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
    public Map<String, Object> getProperties() { return Map.copyOf(properties); }
}
