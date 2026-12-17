package dev.raumplaner.auth;

/** Tells the frontend which header to send the CSRF token in (the token is also in a cookie). */
public record CsrfResponse(String headerName, String token) {}
