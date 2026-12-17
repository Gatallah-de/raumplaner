package dev.raumplaner.common.config;

import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Application settings under the {@code raumplaner.*} prefix.
 *
 * @param campusZone time zone used for opening hours and the week view
 * @param bcryptStrength BCrypt cost factor (12 in production, lower in tests for speed)
 * @param cookieSecure whether cookies get the Secure flag (true behind HTTPS)
 * @param seedDemoData create demo users on startup
 * @param demoPassword password for the demo users; required when {@code seedDemoData} is true
 */
@ConfigurationProperties("raumplaner")
public record RaumplanerProperties(
        ZoneId campusZone, int bcryptStrength, boolean cookieSecure, boolean seedDemoData, String demoPassword) {}
