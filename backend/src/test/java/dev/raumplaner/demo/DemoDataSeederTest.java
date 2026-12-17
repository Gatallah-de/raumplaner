package dev.raumplaner.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import dev.raumplaner.auth.AuthService;
import dev.raumplaner.booking.BookingRepository;
import dev.raumplaner.common.config.RaumplanerProperties;
import dev.raumplaner.room.EquipmentRepository;
import dev.raumplaner.room.Room;
import dev.raumplaner.room.RoomRepository;
import dev.raumplaner.room.RoomType;
import dev.raumplaner.support.IntegrationTest;
import dev.raumplaner.user.Role;
import dev.raumplaner.user.User;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The seeder is not active in the shared test context, so it is constructed by hand here. */
class DemoDataSeederTest extends IntegrationTest {

    @Autowired
    AuthService authService;

    @Autowired
    RoomRepository rooms;

    @Autowired
    EquipmentRepository equipment;

    @Autowired
    BookingRepository bookings;

    private DemoDataSeeder seeder(String demoPassword) {
        var properties = new RaumplanerProperties(ZoneId.of("Europe/Berlin"), 4, false, null, true, demoPassword);
        return new DemoDataSeeder(authService, users, rooms, equipment, bookings, properties, clock);
    }

    @Test
    void createsUsersRoomsAndBookingsAndIsIdempotent() {
        seeder("demo-password-1").run(null);
        seeder("demo-password-1").run(null);

        assertThat(users.findAll())
                .extracting(User::getEmail, User::getRole)
                .containsExactlyInAnyOrder(
                        tuple("student@example.com", Role.STUDENT),
                        tuple("staff@example.com", Role.STAFF),
                        tuple("admin@example.com", Role.ADMIN));
        User admin = users.findByEmail("admin@example.com").orElseThrow();
        assertThat(passwordEncoder.matches("demo-password-1", admin.getPasswordHash())).isTrue();

        assertThat(rooms.findAll()).extracting(Room::getName).containsExactlyInAnyOrder("S-101", "S-102", "S-210", "L-001", "Lab-1");
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT room_id) FROM room_equipment", Integer.class))
                .as("every room has equipment")
                .isEqualTo(5);
        assertThat(bookings.count()).isEqualTo(3);
        assertThat(bookings.findAll()).allSatisfy(b -> assertThat(b.getStartAt()).isAfter(clock.instant()));
    }

    @Test
    void leavesExistingRoomsAlone() {
        rooms.save(new Room("Own room", "Main", 10, RoomType.SEMINAR, List.of()));
        seeder("demo-password-1").run(null);
        assertThat(rooms.count()).isEqualTo(1);
        assertThat(bookings.count()).isZero();
    }

    @Test
    void refusesToRunWithoutAStrongEnoughPassword() {
        assertThatThrownBy(() -> seeder("").run(null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> seeder(null).run(null)).isInstanceOf(IllegalStateException.class);
        assertThat(users.count()).isZero();
    }
}
