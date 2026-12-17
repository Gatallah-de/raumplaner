package dev.raumplaner.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Login rate limiting, under {@code raumplaner.login.*}.
 *
 * @param maxFailures failed attempts (per account and per client IP) that trigger a lock
 * @param lockDuration how long the lock lasts; failures older than this are forgotten
 */
@ConfigurationProperties("raumplaner.login")
public record LoginProperties(int maxFailures, Duration lockDuration) {}
