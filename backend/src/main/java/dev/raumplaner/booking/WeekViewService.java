package dev.raumplaner.booking;

import dev.raumplaner.auth.AuthUser;
import dev.raumplaner.common.config.RaumplanerProperties;
import dev.raumplaner.room.RoomResponse;
import dev.raumplaner.room.RoomService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WeekViewService {

    private final RoomService roomService;
    private final BookingRepository bookings;
    private final BookingRules rules;
    private final RaumplanerProperties properties;
    private final Clock clock;

    public WeekViewService(
            RoomService roomService,
            BookingRepository bookings,
            BookingRules rules,
            RaumplanerProperties properties,
            Clock clock) {
        this.roomService = roomService;
        this.bookings = bookings;
        this.rules = rules;
        this.properties = properties;
        this.clock = clock;
    }

    /** The campus week containing {@code date} (this week if null). */
    @Transactional(readOnly = true)
    public WeekViewResponse week(long roomId, LocalDate date, AuthUser viewer) {
        // Same visibility as the room itself: inactive rooms are 404 for non-admins.
        RoomResponse room = roomService.get(roomId, viewer.isAdmin());
        BookingRules.Week week = date == null ? rules.campusWeek(clock.instant()) : rules.campusWeek(date);

        List<WeekViewResponse.Slot> slots = bookings.findActiveInRoomBetween(roomId, week.from(), week.to()).stream()
                .map(b -> slot(b, viewer))
                .toList();
        return new WeekViewResponse(
                room,
                week.monday(),
                week.monday().plusDays(6),
                properties.campusZone().getId(),
                properties.booking().opensAt(),
                properties.booking().closesAt(),
                slots);
    }

    private static WeekViewResponse.Slot slot(Booking b, AuthUser viewer) {
        boolean mine = b.isOwnedBy(viewer.id());
        boolean details = mine || viewer.isAdmin();
        return new WeekViewResponse.Slot(
                details ? b.getId() : null,
                b.getStartAt(),
                b.getEndAt(),
                mine,
                details ? b.getTitle() : null,
                details ? b.getUser().getDisplayName() : null);
    }
}
