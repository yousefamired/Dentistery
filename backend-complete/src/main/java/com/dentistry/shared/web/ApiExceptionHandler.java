package com.dentistry.shared.web;

import com.dentistry.shared.IllegalMoveException;
import com.dentistry.shared.Violations;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every refusal into a ProblemDetail with a {@code code} the screen can translate. A bug (any other exception) is
 * not caught here: Spring Boot logs it and answers a plain 500.
 */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> handleApiException(ApiException ex) {
        var problem = ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
        problem.setProperty("code", ex.getCode());
        ex.getProperties().forEach(problem::setProperty);
        return ResponseEntity.status(ex.getStatus()).body(problem);
    }

    @ExceptionHandler(IllegalMoveException.class)
    ResponseEntity<ProblemDetail> handleIllegalMove(IllegalMoveException ex) {
        return handleApiException(new ApiException(HttpStatus.CONFLICT, "illegal_move", ex.getMessage()));
    }

    /**
     * The database refused to save. Usually two people did the same thing in the same second and only one could go
     * through, so the other one hears that something changed a moment ago. Or the request had a character that can't be
     * stored. Everything else is our own bug: a 500.
     */
    @ExceptionHandler({DataIntegrityViolationException.class, ConcurrencyFailureException.class})
    ResponseEntity<ProblemDetail> handleDatabaseRefusal(DataAccessException ex) {
        if (ex instanceof DataIntegrityViolationException e) {
            if (Violations.isBadValue(e)) return handleApiException(ApiException.invalid("A value can't be stored"));
            if (!Violations.isDuplicate(e)) throw ex;
        }
        return handleApiException(ApiException.conflict("illegal_move", "Somebody else changed this a moment ago"));
    }

    /**
     * Spring's own errors get a code too. Every 400 Spring raises (bean validation, unreadable JSON,
     * unknown enum value, a date that is no date) means the request was not acceptable. So does 413, a file too big.
     */
    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
                                                          HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problem
                && (problem.getProperties() == null || !problem.getProperties().containsKey("code"))) {
            problem.setProperty("code", switch (statusCode.value()) {
                case 400, 413 -> "validation_failed";
                case 404 -> "not_found";
                case 405 -> "method_not_allowed";
                default -> "error";
            });
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }
}
