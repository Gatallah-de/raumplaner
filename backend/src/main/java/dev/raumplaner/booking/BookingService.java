package dev.raumplaner.booking;

import dev.raumplaner.auth.AuthUser;
import dev.raumplaner.common.error.ApiException;
import dev.raumplaner.room.Room;
import dev.raumplaner.room.RoomRepository;
import dev.raumplaner.user.UserRepository;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {

    /** PostgreSQL error code for a violated EXCLUDE constraint. */
    private static final String EXCLUSION_VIOLATION = "23P01";

    private final BookingRepository bookings;
    private final RoomRepository rooms;
    private final UserRepository users;
    private final BookingRules rules;
    private final Clock clock;

    public BookingService(
            BookingRepository bookings, RoomRepository rooms, UserRepository users, BookingRules rules, Clock clock) {
        this.bookings = bookings;
        this.rooms = rooms;
        this.users = users;
        this.rules = rules;
        this.clock = clock;
    }

    /**
     * Creates a booking. Concurrency, step by step:
     *
     * <ol>
     *   <li>Per-user advisory lock: parallel requests of one user run one after another, so the
     *       weekly limit cannot be exceeded.
     *   <li>Shared lock on the room row ({@code FOR SHARE}): bookings for the same room still run in
     *       parallel, but a deactivation ({@code FOR UPDATE}) waits for them, and they wait for it.
     *   <li>Overlaps are not checked here at all: the EXCLUDE constraint rejects them on insert.
     * </ol>
     */
    @Transactional
    public BookingResponse create(CreateBookingRequest request, AuthUser user) {
        Instant start = request.start().toInstant();
        Instant end = request.end().toInstant();
        rules.checkTimes(start, end);

        bookings.lockUserForBooking(user.id());
        Room room = rooms.findByIdForShare(request.roomId())
                .orElseThrow(() -> ApiException.notFound("ROOM_NOT_FOUND", "Room " + request.roomId() + " does not exist"));
        if (!room.isActive()) {
            throw ApiException.conflict("ROOM_INACTIVE", "Room " + room.getName() + " is not available for booking");
        }
        rules.checkRoom(room, user, request.attendeesOrDefault());
        BookingRules.Week week = rules.campusWeek(start);
        rules.checkWeeklyLimit(user, bookings.countActiveStartingBetween(user.id(), week.from(), week.to()));

        Booking booking = new Booking(
                room, users.getReferenceById(user.id()), request.title(), request.attendeesOrDefault(), start, end,
                clock.instant());
        try {
            return BookingResponse.from(bookings.saveAndFlush(booking));
        } catch (DataIntegrityViolationException e) {
            if (EXCLUSION_VIOLATION.equals(sqlState(e))) {
                throw ApiException.conflict(
                        "BOOKING_CONFLICT", "Room " + room.getName() + " is already booked during this time");
            }
            throw e;
        }
    }

    /** Owner or admin; cancelling twice is harmless; bookings that have ended cannot be cancelled. */
    @Transactional
    public void cancel(long bookingId, AuthUser user) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> ApiException.notFound("BOOKING_NOT_FOUND", "Booking " + bookingId + " does not exist"));
        if (!booking.isOwnedBy(user.id()) && !user.isAdmin()) {
            throw ApiException.forbidden("NOT_BOOKING_OWNER", "Only the person who booked or an admin can cancel");
        }
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return;
        }
        Instant now = clock.instant();
        if (!booking.getEndAt().isAfter(now)) {
            throw ApiException.unprocessable("BOOKING_ALREADY_ENDED", "Bookings that have ended cannot be cancelled");
        }
        booking.cancel(now);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> mine(AuthUser user, BookingScope scope) {
        Instant now = clock.instant();
        List<Booking> result = switch (scope) {
            case UPCOMING -> bookings.findUpcoming(user.id(), now);
            case PAST -> bookings.findPast(user.id(), now, Limit.of(100));
        };
        return result.stream().map(BookingResponse::from).toList();
    }

    private static String sqlState(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
        }
        return null;
    }
}
