package dev.raumplaner.common.error;

import java.util.List;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * A business error that becomes an RFC 9457 Problem Details response with a machine-readable
 * {@code code}. Spring's {@code ResponseEntityExceptionHandler} renders it.
 */
public class ApiException extends ErrorResponseException {

    private final String code;

    public ApiException(HttpStatus status, String code, String title, String detail) {
        super(status, ProblemDetail.forStatusAndDetail(status, detail), null);
        this.code = code;
        getBody().setTitle(title);
        getBody().setProperty(GlobalExceptionHandler.CODE, code);
    }

    public String getCode() {
        return code;
    }

    /** Same shape as bean-validation errors, for checks that need the database (e.g. unknown codes). */
    public static ApiException validation(List<ApiFieldError> errors) {
        ApiException ex = new ApiException(
                HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Validation failed", "Request validation failed");
        ex.getBody().setProperty(GlobalExceptionHandler.ERRORS, errors);
        return ex;
    }

    public static ApiException conflict(String code, String detail) {
        return new ApiException(HttpStatus.CONFLICT, code, "Conflict", detail);
    }

    public static ApiException notFound(String code, String detail) {
        return new ApiException(HttpStatus.NOT_FOUND, code, "Not found", detail);
    }

    public static ApiException unprocessable(String code, String detail) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, code, "Rule violated", detail);
    }

    /** 429 with a Retry-After header (whole seconds, rounded up) and the same value in the body. */
    public static ApiException tooManyRequests(String code, String detail, Duration retryAfter) {
        ApiException ex = new ApiException(HttpStatus.TOO_MANY_REQUESTS, code, "Too Many Requests", detail);
        long seconds = Math.max(1, (retryAfter.toMillis() + 999) / 1000);
        ex.getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
        ex.getBody().setProperty("retryAfterSeconds", seconds);
        return ex;
    }

    public static ApiException forbidden(String code, String detail) {
        return new ApiException(HttpStatus.FORBIDDEN, code, "Forbidden", detail);
    }

    public static ApiException unauthenticated() {
        return new ApiException(
                HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Unauthorized", "Authentication required");
    }
}
