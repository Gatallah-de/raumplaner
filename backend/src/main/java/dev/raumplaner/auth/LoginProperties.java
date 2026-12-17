package dev.raumplaner.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Login rate limiting, under {@code raumplaner.login.*}.
 *
 * @param maxFailuresPerAccount failed attempts for one account that lock it
 * @param maxFailuresPerIp failed attempts from one client IP that lock it; higher than per account
 *     because many people can share one IP (campus network, NAT)
 * @param lockDuration how long a lock lasts; failures older than this are forgotten
 */
@ConfigurationProperties("raumplaner.login")
public record LoginProperties(int maxFailuresPerAccount, int maxFailuresPerIp, Duration lockDuration) {}
