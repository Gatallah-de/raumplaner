package dev.raumplaner.booking;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.raumplaner.room.Room;
import dev.raumplaner.room.RoomRepository;
import dev.raumplaner.room.RoomType;
import dev.raumplaner.support.IntegrationTest;
import dev.raumplaner.user.Role;
import dev.raumplaner.user.User;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** "Now" is Monday 1 March 2027 (see IntegrationTest.NOW). */
class WeekViewIntegrationTest extends IntegrationTest {

    @Autowired
    RoomRepository rooms;

    private User sam;
    private User sophie;
    private RequestPostProcessor asSam;
    private RequestPostProcessor asAdmin;
    private long roomId;

    @BeforeEach
    void setUp() {
        sam = createUser("sam@example.com", "student password", Role.STUDENT);
        sophie = createUser("sophie@example.com", "staff password", Role.STAFF);
        asSam = user(principal(sam));
        asAdmin = user(principal(createUser("admin@example.com", "admin password", Role.ADMIN)));
        roomId = rooms.save(new Room("S-1", "Main", 20, RoomType.SEMINAR, List.of())).getId();
    }

    private ResultActions week(RequestPostProcessor who, String start) throws Exception {
        var request = get("/api/rooms/" + roomId + "/week").with(who);
        if (start != null) {
            request.param("start", start);
        }
        return mvc.perform(request);
    }

    @Test
    void containsTheBookingsFromMondayToSundayInOrder() throws Exception {
        insertBooking(roomId, sam, "Before", "2027-02-28T21:00+01:00", "2027-02-28T22:00+01:00"); // Sunday before
        insertBooking(roomId, sam, "Sunday", "2027-03-07T21:00+01:00", "2027-03-07T22:00+01:00");
        insertBooking(roomId, sam, "Monday", "2027-03-01T07:00+01:00", "2027-03-01T08:00+01:00");
        insertBooking(roomId, sam, "After", "2027-03-08T07:00+01:00", "2027-03-08T08:00+01:00"); // next Monday
        long otherRoom = rooms.save(new Room("S-2", "Main", 20, RoomType.SEMINAR, List.of())).getId();
        insertBooking(otherRoom, sam, "Elsewhere", "2027-03-02T10:00+01:00", "2027-03-02T11:00+01:00");

        week(asSam, "2027-03-01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.room.name").value("S-1"))
                .andExpect(jsonPath("$.weekStart").value("2027-03-01"))
                .andExpect(jsonPath("$.weekEnd").value("2027-03-07"))
                .andExpect(jsonPath("$.timeZone").value("Europe/Berlin"))
                .andExpect(jsonPath("$.opensAt").value("07:00:00"))
                .andExpect(jsonPath("$.closesAt").value("22:00:00"))
                .andExpect(jsonPath("$.bookings[*].title", contains("Monday", "Sunday")))
                .andExpect(jsonPath("$.bookings[0].start").value("2027-03-01T06:00:00Z"));
    }

    @Test
    void anyDayGivesItsWeekAndTheDefaultIsThisWeek() throws Exception {
        week(asSam, "2027-03-05").andExpect(jsonPath("$.weekStart").value("2027-03-01"));
        week(asSam, "2027-03-07").andExpect(jsonPath("$.weekStart").value("2027-03-01"));
        week(asSam, "2027-03-08").andExpect(jsonPath("$.weekStart").value("2027-03-08"));
        week(asSam, null).andExpect(jsonPath("$.weekStart").value("2027-03-01"));
    }

    @Test
    void cancelledBookingsAreNotShown() throws Exception {
        long id = insertBooking(roomId, sam, "Gone", "2027-03-02T10:00+01:00", "2027-03-02T11:00+01:00");
        jdbc.update("UPDATE bookings SET status = 'CANCELLED', cancelled_at = now() WHERE id = ?", id);

        week(asSam, "2027-03-01").andExpect(jsonPath("$.bookings").isEmpty());
    }

    @Nested
    class Privacy {

        @BeforeEach
        void bookings() {
            insertBooking(roomId, sam, "Sam's study group", "2027-03-02T10:00+01:00", "2027-03-02T11:00+01:00");
            insertBooking(roomId, sophie, "Sophie's exam board", "2027-03-02T12:00+01:00", "2027-03-02T13:00+01:00");
        }

        @Test
        void othersSeeOnlyThatTheRoomIsTaken() throws Exception {
            week(asSam, "2027-03-01")
                    .andExpect(jsonPath("$.bookings[0].mine").value(true))
                    .andExpect(jsonPath("$.bookings[0].title").value("Sam's study group"))
                    .andExpect(jsonPath("$.bookings[0].bookedBy").value("Test STUDENT"))
                    .andExpect(jsonPath("$.bookings[1].mine").value(false))
                    .andExpect(jsonPath("$.bookings[1].id", nullValue()))
                    .andExpect(jsonPath("$.bookings[1].title", nullValue()))
                    .andExpect(jsonPath("$.bookings[1].bookedBy", nullValue()))
                    .andExpect(jsonPath("$.bookings[1].start").value("2027-03-02T11:00:00Z"));
        }

        @Test
        void adminsSeeEverything() throws Exception {
            week(asAdmin, "2027-03-01")
                    .andExpect(jsonPath("$.bookings[*].title", contains("Sam's study group", "Sophie's exam board")))
                    .andExpect(jsonPath("$.bookings[*].bookedBy", contains("Test STUDENT", "Test STAFF")))
                    .andExpect(jsonPath("$.bookings[*].mine", contains(false, false)));
        }
    }

    @Nested
    class DaylightSaving {

        @Test
        void springForwardWeek() throws Exception {
            // Week of 22 March 2027; clocks go forward on Sunday 28 March.
            insertBooking(roomId, sam, "Monday CET", "2027-03-22T07:00+01:00", "2027-03-22T08:00+01:00");
            insertBooking(roomId, sam, "Sunday CEST", "2027-03-28T21:00+02:00", "2027-03-28T22:00+02:00");
            insertBooking(roomId, sam, "Next Monday", "2027-03-29T07:00+02:00", "2027-03-29T08:00+02:00");

            week(asSam, "2027-03-24")
                    .andExpect(jsonPath("$.weekStart").value("2027-03-22"))
                    .andExpect(jsonPath("$.bookings[*].title", contains("Monday CET", "Sunday CEST")))
                    .andExpect(jsonPath("$.bookings[*].start", contains("2027-03-22T06:00:00Z", "2027-03-28T19:00:00Z")));
        }

        @Test
        void fallBackWeek() throws Exception {
            // Week of 25 October 2027; clocks go back on Sunday 31 October.
            insertBooking(roomId, sam, "Monday CEST", "2027-10-25T07:00+02:00", "2027-10-25T08:00+02:00");
            insertBooking(roomId, sam, "Sunday CET", "2027-10-31T21:00+01:00", "2027-10-31T22:00+01:00");
            insertBooking(roomId, sam, "Next Monday", "2027-11-01T00:00+01:00", "2027-11-01T01:00+01:00");

            week(asSam, "2027-10-31")
                    .andExpect(jsonPath("$.weekStart").value("2027-10-25"))
                    .andExpect(jsonPath("$.weekEnd").value("2027-10-31"))
                    .andExpect(jsonPath("$.bookings[*].title", contains("Monday CEST", "Sunday CET")));
        }
    }

    @Nested
    class Errors {

        @Test
        void inactiveRoomsAreHiddenFromNonAdmins() throws Exception {
            jdbc.update("UPDATE rooms SET active = false WHERE id = ?", roomId);

            week(asSam, "2027-03-01")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ROOM_NOT_FOUND"));
            week(asAdmin, "2027-03-01").andExpect(status().isOk());
        }

        @Test
        void unknownRoom() throws Exception {
            mvc.perform(get("/api/rooms/999/week").with(asSam))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ROOM_NOT_FOUND"));
        }

        @Test
        void malformedStart() throws Exception {
            week(asSam, "next week")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[0].field").value("start"));
        }

        @Test
        void requiresLogin() throws Exception {
            mvc.perform(get("/api/rooms/" + roomId + "/week")).andExpect(status().isUnauthorized());
        }
    }
}
