package dev.raumplaner.common.config;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Application settings under the {@code raumplaner.*} prefix.
 *
 * @param campusZone time zone used for opening hours, the booking grid and weeks
 * @param bcryptStrength BCrypt cost factor (12 in production, lower in tests for speed)
 * @param cookieSecure whether cookies get the Secure flag (true behind HTTPS)
 * @param booking booking rules
 * @param seedDemoData create demo users on startup
 * @param demoPassword password for the demo users; required when {@code seedDemoData} is true
 */
@ConfigurationProperties("raumplaner")
public record RaumplanerProperties(
        ZoneId campusZone,
        int bcryptStrength,
        boolean cookieSecure,
        Booking booking,
        boolean seedDemoData,
        String demoPassword) {

    /**
     * @param opensAt earliest start, campus time
     * @param closesAt latest end, campus time
     * @param slotMinutes bookings start and end on multiples of this
     * @param maxDuration longest allowed booking
     * @param weeklyLimitStudent active bookings per campus week for students
     * @param weeklyLimitStaff active bookings per campus week for staff
     */
    public record Booking(
            LocalTime opensAt,
            LocalTime closesAt,
            int slotMinutes,
            Duration maxDuration,
            int weeklyLimitStudent,
            int weeklyLimitStaff) {}
}
