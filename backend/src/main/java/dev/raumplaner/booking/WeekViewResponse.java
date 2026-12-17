package dev.raumplaner.booking;

import dev.raumplaner.room.RoomResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * One room's bookings from Monday 00:00 to the next Monday 00:00 in campus time. Booking times are
 * UTC instants; {@code timeZone} says how to display them.
 *
 * @param weekStart the Monday of the week
 * @param weekEnd the Sunday of the week (inclusive)
 */
public record WeekViewResponse(
        RoomResponse room,
        LocalDate weekStart,
        LocalDate weekEnd,
        String timeZone,
        LocalTime opensAt,
        LocalTime closesAt,
        List<Slot> bookings) {

    /**
     * A booked period. {@code title} and {@code bookedBy} are only filled for the viewer's own
     * bookings and for admins; everyone else just sees that the room is taken.
     */
    public record Slot(Long id, Instant start, Instant end, boolean mine, String title, String bookedBy) {}
}
