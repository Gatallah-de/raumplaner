package dev.raumplaner.booking;

import java.time.Instant;

/** Times are UTC instants (ISO-8601 with Z); the frontend shows them in campus time. */
public record BookingResponse(
        Long id,
        RoomSummary room,
        String title,
        int attendees,
        Instant start,
        Instant end,
        BookingStatus status,
        Instant createdAt,
        Instant cancelledAt) {

    public record RoomSummary(Long id, String name, String building) {}

    public static BookingResponse from(Booking b) {
        var room = new RoomSummary(b.getRoom().getId(), b.getRoom().getName(), b.getRoom().getBuilding());
        return new BookingResponse(
                b.getId(), room, b.getTitle(), b.getAttendees(), b.getStartAt(), b.getEndAt(), b.getStatus(),
                b.getCreatedAt(), b.getCancelledAt());
    }
}
