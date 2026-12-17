package dev.raumplaner.booking;

import dev.raumplaner.auth.AuthUser;
import dev.raumplaner.common.config.RaumplanerProperties;
import dev.raumplaner.common.error.ApiException;
import dev.raumplaner.common.error.ApiFieldError;
import dev.raumplaner.room.Room;
import dev.raumplaner.room.RoomType;
import dev.raumplaner.user.Role;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * The booking rules, ported from the earlier project's BookingRulesEngine and ReservationLogic.
 * Pure checks without database access; each violation has its own error code.
 */
@Component
public class BookingRules {

    private final RaumplanerProperties.Booking config;
    private final RaumplanerProperties properties;
    private final Clock clock;

    public BookingRules(RaumplanerProperties properties, Clock clock) {
        this.properties = properties;
        this.config = properties.booking();
        this.clock = clock;
    }

    /** Order, not in the past, on the slot grid, within opening hours on one day, not too long. */
    public void checkTimes(Instant start, Instant end) {
        if (!end.isAfter(start)) {
            throw ApiException.validation(List.of(new ApiFieldError("end", "must be after start")));
        }
        if (start.isBefore(clock.instant())) {
            throw ApiException.unprocessable("BOOKING_IN_PAST", "Bookings cannot start in the past");
        }
        ZonedDateTime localStart = start.atZone(properties.campusZone());
        ZonedDateTime localEnd = end.atZone(properties.campusZone());
        if (!onGrid(localStart) || !onGrid(localEnd)) {
            throw ApiException.unprocessable(
                    "BOOKING_OFF_GRID",
                    "Bookings must start and end on " + config.slotMinutes() + "-minute steps");
        }
        if (Duration.between(start, end).compareTo(config.maxDuration()) > 0) {
            throw ApiException.unprocessable(
                    "BOOKING_TOO_LONG", "A booking may last at most " + config.maxDuration().toHours() + " hours");
        }
        boolean sameDay = localStart.toLocalDate().equals(localEnd.toLocalDate());
        if (!sameDay
                || localStart.toLocalTime().isBefore(config.opensAt())
                || localEnd.toLocalTime().isAfter(config.closesAt())) {
            throw ApiException.unprocessable(
                    "OUTSIDE_OPENING_HOURS",
                    "Rooms can be booked between " + config.opensAt() + " and " + config.closesAt());
        }
    }

    /** Attendees must fit, and students may only book seminar rooms. */
    public void checkRoom(Room room, AuthUser user, int attendees) {
        if (attendees > room.getCapacity()) {
            throw ApiException.unprocessable(
                    "CAPACITY_EXCEEDED", "Room " + room.getName() + " holds at most " + room.getCapacity() + " people");
        }
        if (user.role() == Role.STUDENT && room.getType() != RoomType.SEMINAR) {
            throw ApiException.unprocessable("ROOM_TYPE_NOT_ALLOWED", "Students can only book seminar rooms");
        }
    }

    /** {@code bookingsThatWeek} = the user's active bookings in the campus week of the new booking. */
    public void checkWeeklyLimit(AuthUser user, long bookingsThatWeek) {
        int limit = weeklyLimit(user.role());
        if (bookingsThatWeek >= limit) {
            throw ApiException.unprocessable(
                    "WEEKLY_LIMIT_REACHED", "You can have at most " + limit + " bookings per week");
        }
    }

    public int weeklyLimit(Role role) {
        return switch (role) {
            case STUDENT -> config.weeklyLimitStudent();
            case STAFF -> config.weeklyLimitStaff();
            case ADMIN -> Integer.MAX_VALUE;
        };
    }

    /** Monday 00:00 to next Monday 00:00 in campus time, around the given instant (DST-safe). */
    public Week campusWeek(Instant instant) {
        return campusWeek(instant.atZone(properties.campusZone()).toLocalDate());
    }

    /** The campus week containing the given date. */
    public Week campusWeek(LocalDate date) {
        ZoneId zone = properties.campusZone();
        LocalDate monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return new Week(
                monday, monday.atStartOfDay(zone).toInstant(), monday.plusWeeks(1).atStartOfDay(zone).toInstant());
    }

    /** Half-open interval [from, to) of the week starting on {@code monday}. */
    public record Week(LocalDate monday, Instant from, Instant to) {}

    private boolean onGrid(ZonedDateTime time) {
        return time.getSecond() == 0 && time.getNano() == 0 && time.getMinute() % config.slotMinutes() == 0;
    }
}
