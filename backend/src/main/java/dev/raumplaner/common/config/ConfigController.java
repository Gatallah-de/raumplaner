package dev.raumplaner.common.config;

import java.time.LocalTime;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The settings the frontend needs to show and pick times correctly, so it never keeps its own
 * copy. Public: nothing here is secret, and the login page can use it too.
 */
@RestController
class ConfigController {

    private final RaumplanerProperties properties;

    ConfigController(RaumplanerProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/api/config")
    ClientConfig config() {
        RaumplanerProperties.Booking booking = properties.booking();
        return new ClientConfig(
                properties.campusZone().getId(),
                booking.opensAt(),
                booking.closesAt(),
                booking.slotMinutes(),
                (int) booking.maxDuration().toMinutes(),
                new ClientConfig.WeeklyLimits(booking.weeklyLimitStudent(), booking.weeklyLimitStaff()));
    }

    /**
     * @param timeZone campus time zone (IANA id); all dates and times in the UI are in this zone
     * @param opensAt earliest booking start, campus time
     * @param closesAt latest booking end, campus time
     * @param slotMinutes bookings start and end on multiples of this
     * @param maxDurationMinutes longest allowed booking
     * @param weeklyLimits active bookings per campus week; admins have no limit
     */
    record ClientConfig(
            String timeZone,
            LocalTime opensAt,
            LocalTime closesAt,
            int slotMinutes,
            int maxDurationMinutes,
            WeeklyLimits weeklyLimits) {

        record WeeklyLimits(int student, int staff) {}
    }
}
