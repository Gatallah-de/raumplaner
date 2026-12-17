package dev.raumplaner.common.error;

/** One entry of the {@code errors} list in a validation error response. */
public record ApiFieldError(String field, String message) {}
