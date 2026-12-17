package dev.raumplaner.demo;

import dev.raumplaner.auth.AuthService;
import dev.raumplaner.booking.Booking;
import dev.raumplaner.booking.BookingRepository;
import dev.raumplaner.common.config.RaumplanerProperties;
import dev.raumplaner.room.EquipmentRepository;
import dev.raumplaner.room.Room;
import dev.raumplaner.room.RoomEquipment;
import dev.raumplaner.room.RoomRepository;
import dev.raumplaner.room.RoomType;
import dev.raumplaner.user.Role;
import dev.raumplaner.user.User;
import dev.raumplaner.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demo data for trying the app, only when {@code SEED_DEMO_DATA=true}: one user per role (password
 * from {@code DEMO_PASSWORD}, never logged), five rooms and a few bookings in the coming days.
 * Safe to run on every start: users that exist are kept, rooms and bookings are only added to an
 * empty room list.
 */
@Component
@ConditionalOnBooleanProperty("raumplaner.seed-demo-data")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final AuthService authService;
    private final UserRepository users;
    private final RoomRepository rooms;
    private final EquipmentRepository equipment;
    private final BookingRepository bookings;
    private final RaumplanerProperties properties;
    private final Clock clock;

    public DemoDataSeeder(
            AuthService authService,
            UserRepository users,
            RoomRepository rooms,
            EquipmentRepository equipment,
            BookingRepository bookings,
            RaumplanerProperties properties,
            Clock clock) {
        this.authService = authService;
        this.users = users;
        this.rooms = rooms;
        this.equipment = equipment;
        this.bookings = bookings;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String password = properties.demoPassword();
        if (password == null || password.length() < 10) {
            throw new IllegalStateException("SEED_DEMO_DATA=true requires DEMO_PASSWORD with at least 10 characters");
        }
        User student = user("student@example.com", "Sam Student", Role.STUDENT, password);
        User staff = user("staff@example.com", "Sophie Staff", Role.STAFF, password);
        User admin = user("admin@example.com", "Alex Admin", Role.ADMIN, password);

        if (rooms.count() > 0) {
            return;
        }
        Room s101 = room("S-101", "Main building", 12, RoomType.SEMINAR, Map.of("WHITEBOARD", 2, "PROJECTOR", 1));
        Room s102 = room("S-102", "Main building", 24, RoomType.SEMINAR, Map.of("SMARTBOARD", 1, "VIDEO_CONFERENCE", 1));
        room("S-210", "Library", 6, RoomType.SEMINAR, Map.of("WHITEBOARD", 1));
        Room l001 = room("L-001", "Main building", 180, RoomType.LECTURE, Map.of("PROJECTOR", 2, "SOUND_SYSTEM", 1, "DOCUMENT_CAMERA", 1));
        room("Lab-1", "Engineering", 24, RoomType.LAB, Map.of("PC_WORKSTATIONS", 24, "PROJECTOR", 1));
        log.info("Created 5 demo rooms");

        // A few bookings in the coming days, so the week views are not empty.
        LocalDate today = LocalDate.ofInstant(clock.instant(), properties.campusZone());
        book(l001, staff, "Algorithms lecture", 120, today.plusDays(1), "10:00", "12:00");
        book(s101, student, "Study group", 4, today.plusDays(2), "14:00", "15:30");
        book(s102, admin, "Room equipment check", 1, today.plusDays(3), "09:00", "09:30");
    }

    private User user(String email, String displayName, Role role, String password) {
        return users.findByEmail(email).orElseGet(() -> {
            authService.createUser(email, password, displayName, role);
            log.info("Created demo user {} ({})", email, role);
            return users.findByEmail(email).orElseThrow();
        });
    }

    private Room room(String name, String building, int capacity, RoomType type, Map<String, Integer> items) {
        List<RoomEquipment> list = equipment.findByCodeIn(items.keySet()).stream()
                .map(e -> new RoomEquipment(e, items.get(e.getCode())))
                .toList();
        return rooms.save(new Room(name, building, capacity, type, list));
    }

    private void book(Room room, User user, String title, int attendees, LocalDate date, String from, String to) {
        Instant start = date.atTime(LocalTime.parse(from)).atZone(properties.campusZone()).toInstant();
        Instant end = date.atTime(LocalTime.parse(to)).atZone(properties.campusZone()).toInstant();
        bookings.save(new Booking(room, user, title, attendees, start, end, clock.instant()));
    }
}
