package dev.raumplaner.room;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.raumplaner.support.IntegrationTest;
import dev.raumplaner.user.Role;
import dev.raumplaner.user.User;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Times are Berlin time; before 28 March 2027 that is +01:00, from then on +02:00. */
class RoomSearchIntegrationTest extends IntegrationTest {

    @Autowired
    RoomRepository rooms;

    @Autowired
    EquipmentRepository equipment;

    private User owner;
    private RequestPostProcessor student;
    private long small;
    private long large;
    private long lab;

    @BeforeEach
    void setUp() {
        owner = createUser("staff@example.com", "staff password", Role.STAFF);
        student = user(principal(createUser("student@example.com", "student password", Role.STUDENT)));
        small = room("S-1", 10, RoomType.SEMINAR, Map.of("WHITEBOARD", 1));
        large = room("S-2", 40, RoomType.SEMINAR, Map.of("WHITEBOARD", 2, "PROJECTOR", 1));
        lab = room("Lab-1", 24, RoomType.LAB, Map.of("PROJECTOR", 1, "PC_WORKSTATIONS", 24));
    }

    private long room(String name, int capacity, RoomType type, Map<String, Integer> items) {
        List<RoomEquipment> list = equipment.findByCodeIn(items.keySet()).stream()
                .map(e -> new RoomEquipment(e, items.get(e.getCode())))
                .toList();
        return rooms.save(new Room(name, "Main", capacity, type, list)).getId();
    }

    private ResultActions search(String... params) throws Exception {
        var request = get("/api/rooms").with(student);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request);
    }

    @Nested
    class Filters {

        @Test
        void withoutFiltersListsAllActiveRoomsByName() throws Exception {
            room("Old", 10, RoomType.SEMINAR, Map.of());
            jdbc.update("UPDATE rooms SET active = false WHERE name = 'Old'");

            search().andExpect(status().isOk()).andExpect(jsonPath("$[*].name", contains("Lab-1", "S-1", "S-2")));
        }

        @Test
        void minCapacity() throws Exception {
            search("minCapacity", "24").andExpect(jsonPath("$[*].name", contains("Lab-1", "S-2")));
            search("minCapacity", "41").andExpect(jsonPath("$").isEmpty());
        }

        @Test
        void type() throws Exception {
            search("type", "SEMINAR").andExpect(jsonPath("$[*].name", contains("S-1", "S-2")));
        }

        @Test
        void equipmentMeansAllOfThem() throws Exception {
            search("equipment", "PROJECTOR").andExpect(jsonPath("$[*].name", contains("Lab-1", "S-2")));
            search("equipment", "PROJECTOR,WHITEBOARD").andExpect(jsonPath("$[*].name", contains("S-2")));
            search("equipment", "PROJECTOR", "equipment", "WHITEBOARD")
                    .andExpect(jsonPath("$[*].name", contains("S-2")));
        }

        @Test
        void filtersCombine() throws Exception {
            search("type", "SEMINAR", "minCapacity", "20", "equipment", "WHITEBOARD")
                    .andExpect(jsonPath("$[*].name", contains("S-2")));
        }
    }

    @Nested
    class FreeInTimeWindow {

        @Test
        void excludesRoomsWithAnOverlappingBooking() throws Exception {
            insertBooking(small, owner, "Taken", "2027-03-02T10:00+01:00", "2027-03-02T11:00+01:00");

            search("date", "2027-03-02", "from", "10:30", "to", "12:00")
                    .andExpect(jsonPath("$[*].name", contains("Lab-1", "S-2")));
            search("date", "2027-03-02", "from", "09:00", "to", "10:15")
                    .andExpect(jsonPath("$[*].name", contains("Lab-1", "S-2")));
        }

        @Test
        void backToBackCountsAsFree() throws Exception {
            insertBooking(small, owner, "Taken", "2027-03-02T10:00+01:00", "2027-03-02T11:00+01:00");

            search("date", "2027-03-02", "from", "11:00", "to", "12:00")
                    .andExpect(jsonPath("$[*].name", contains("Lab-1", "S-1", "S-2")));
            search("date", "2027-03-02", "from", "09:00", "to", "10:00")
                    .andExpect(jsonPath("$[*].name", contains("Lab-1", "S-1", "S-2")));
        }

        @Test
        void cancelledBookingsDoNotBlock() throws Exception {
            long id = insertBooking(small, owner, "Taken", "2027-03-02T10:00+01:00", "2027-03-02T11:00+01:00");
            jdbc.update("UPDATE bookings SET status = 'CANCELLED', cancelled_at = now() WHERE id = ?", id);

            search("date", "2027-03-02", "from", "10:00", "to", "11:00")
                    .andExpect(jsonPath("$[*].name", contains("Lab-1", "S-1", "S-2")));
        }

        @Test
        void otherDaysDoNotMatter() throws Exception {
            insertBooking(small, owner, "Taken", "2027-03-03T10:00+01:00", "2027-03-03T11:00+01:00");

            search("date", "2027-03-02", "from", "10:00", "to", "11:00")
                    .andExpect(jsonPath("$[*].name", contains("Lab-1", "S-1", "S-2")));
        }

        @Test
        void combinesWithTheOtherFilters() throws Exception {
            insertBooking(large, owner, "Taken", "2027-03-02T10:00+01:00", "2027-03-02T11:00+01:00");

            search("date", "2027-03-02", "from", "10:00", "to", "11:00", "equipment", "PROJECTOR")
                    .andExpect(jsonPath("$[*].name", contains("Lab-1")));
        }

        @Test
        void windowIsCampusTimeAcrossTheDaylightSavingSwitch() throws Exception {
            // 28 March 2027: clocks go forward. 10:00 local is 08:00 UTC, not 09:00 UTC.
            insertBooking(lab, owner, "Taken", "2027-03-28T08:00Z", "2027-03-28T09:00Z");

            search("date", "2027-03-28", "from", "10:00", "to", "11:00")
                    .andExpect(jsonPath("$[*].name", contains("S-1", "S-2")));
            search("date", "2027-03-28", "from", "11:00", "to", "12:00")
                    .andExpect(jsonPath("$[*].name", contains("Lab-1", "S-1", "S-2")));
        }
    }

    @Nested
    class Validation {

        @Test
        void timeWindowNeedsDateFromAndTo() throws Exception {
            search("date", "2027-03-02")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("from", "to")));
            search("from", "10:00", "to", "11:00")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field", contains("date")));
        }

        @Test
        void toMustBeAfterFrom() throws Exception {
            search("date", "2027-03-02", "from", "11:00", "to", "11:00")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("to"))
                    .andExpect(jsonPath("$.errors[0].message").value("must be after from"));
        }

        @Test
        void malformedValuesNameTheirField() throws Exception {
            search("date", "02.03.2027", "from", "25:00", "to", "11:00", "type", "GYM", "minCapacity", "many")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("date", "from", "type", "minCapacity")))
                    .andExpect(jsonPath("$.errors[0].message").value("has an invalid value"));
        }

        @Test
        void minCapacityMustBePositive() throws Exception {
            search("minCapacity", "0")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("minCapacity"));
        }

        @Test
        void unknownEquipmentCode() throws Exception {
            search("equipment", "PROJECTOR,TELEPORTER")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("equipment"))
                    .andExpect(jsonPath("$.errors[0].message").value("unknown equipment code 'TELEPORTER'"));
        }

        @Test
        void requiresLogin() throws Exception {
            mvc.perform(get("/api/rooms").param("minCapacity", "1")).andExpect(status().isUnauthorized());
        }
    }
}
