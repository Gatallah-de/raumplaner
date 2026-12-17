package dev.raumplaner.booking;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.raumplaner.room.Room;
import dev.raumplaner.room.RoomRepository;
import dev.raumplaner.room.RoomType;
import dev.raumplaner.support.IntegrationTest;
import dev.raumplaner.user.Role;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Times in this class are Berlin time in March 2027 before the DST switch, i.e. +01:00. */
class BookingIntegrationTest extends IntegrationTest {

    @Autowired
    RoomRepository rooms;

    private RequestPostProcessor student;
    private RequestPostProcessor otherStudent;
    private RequestPostProcessor staff;
    private RequestPostProcessor admin;
    private long seminar;
    private long lecture;

    @BeforeEach
    void setUp() {
        student = user(principal(createUser("student@example.com", "student password", Role.STUDENT)));
        otherStudent = user(principal(createUser("other@example.com", "other password", Role.STUDENT)));
        staff = user(principal(createUser("staff@example.com", "staff password", Role.STAFF)));
        admin = user(principal(createUser("admin@example.com", "admin password", Role.ADMIN)));
        seminar = rooms.save(new Room("S-101", "Main", 12, RoomType.SEMINAR, List.of())).getId();
        lecture = rooms.save(new Room("L-001", "Main", 200, RoomType.LECTURE, List.of())).getId();
    }

    private ResultActions book(RequestPostProcessor who, long roomId, String start, String end) throws Exception {
        return mvc.perform(post("/api/bookings")
                .with(who)
                .with(xsrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"roomId": %d, "title": "Study group", "attendees": 4,
                         "start": "2027-03-%s:00+01:00", "end": "2027-03-%s:00+01:00"}
                        """.formatted(roomId, start, end)));
    }

    /** Books and returns the new id; start/end like "02T10:00". */
    private long bookId(RequestPostProcessor who, long roomId, String start, String end) throws Exception {
        String body = book(who, roomId, start, end)
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions cancel(RequestPostProcessor who, long bookingId) throws Exception {
        return mvc.perform(delete("/api/bookings/" + bookingId).with(who).with(xsrf()));
    }

    @Nested
    class Create {

        @Test
        void returnsTheBookingInUtc() throws Exception {
            book(student, seminar, "02T10:00", "02T11:30")
                    .andExpect(status().isCreated())
                    .andExpect(header().exists("Location"))
                    .andExpect(jsonPath("$.room.name").value("S-101"))
                    .andExpect(jsonPath("$.start").value("2027-03-02T09:00:00Z"))
                    .andExpect(jsonPath("$.end").value("2027-03-02T10:30:00Z"))
                    .andExpect(jsonPath("$.attendees").value(4))
                    .andExpect(jsonPath("$.status").value("ACTIVE"));
        }

        @Test
        void overlappingBookingIsRejected() throws Exception {
            bookId(student, seminar, "02T10:00", "02T11:00");

            book(otherStudent, seminar, "02T10:30", "02T11:30")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("BOOKING_CONFLICT"));
            book(otherStudent, seminar, "02T09:00", "02T12:00")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("BOOKING_CONFLICT"));
        }

        @Test
        void backToBackBookingsAreFine() throws Exception {
            bookId(student, seminar, "02T10:00", "02T11:00");
            book(otherStudent, seminar, "02T11:00", "02T12:00").andExpect(status().isCreated());
            book(otherStudent, seminar, "02T09:00", "02T10:00").andExpect(status().isCreated());
        }

        @Test
        void sameTimeInAnotherRoomIsFine() throws Exception {
            bookId(staff, lecture, "02T10:00", "02T11:00");
            book(student, seminar, "02T10:00", "02T11:00").andExpect(status().isCreated());
        }

        @Test
        void cancelledSlotCanBeBookedAgain() throws Exception {
            long id = bookId(student, seminar, "02T10:00", "02T11:00");
            cancel(student, id).andExpect(status().isNoContent());

            book(otherStudent, seminar, "02T10:00", "02T11:00").andExpect(status().isCreated());
        }

        @Test
        void studentsCannotBookLectureHalls() throws Exception {
            book(student, lecture, "02T10:00", "02T11:00")
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("ROOM_TYPE_NOT_ALLOWED"));
            book(staff, lecture, "02T10:00", "02T11:00").andExpect(status().isCreated());
        }

        @Test
        void studentWeeklyLimitIsFive() throws Exception {
            for (int day = 2; day <= 6; day++) {
                bookId(student, seminar, "0%dT10:00".formatted(day), "0%dT11:00".formatted(day));
            }
            book(student, seminar, "07T10:00", "07T11:00")
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("WEEKLY_LIMIT_REACHED"));
            // Next week (Monday 8 March) is a new week.
            book(student, seminar, "08T10:00", "08T11:00").andExpect(status().isCreated());
        }

        @Test
        void cancelledBookingsDoNotCountTowardsTheLimit() throws Exception {
            long first = bookId(student, seminar, "02T10:00", "02T11:00");
            for (int day = 3; day <= 6; day++) {
                bookId(student, seminar, "0%dT10:00".formatted(day), "0%dT11:00".formatted(day));
            }
            cancel(student, first).andExpect(status().isNoContent());

            book(student, seminar, "07T10:00", "07T11:00").andExpect(status().isCreated());
        }

        @Test
        void ruleViolationsUseTheirOwnCodes() throws Exception {
            book(student, seminar, "01T07:00", "01T08:00") // "now" is 08:00 on 1 March
                    .andExpect(jsonPath("$.code").value("BOOKING_IN_PAST"));
            book(student, seminar, "02T10:00", "02T14:15").andExpect(jsonPath("$.code").value("BOOKING_TOO_LONG"));
            book(student, seminar, "02T10:10", "02T11:00").andExpect(jsonPath("$.code").value("BOOKING_OFF_GRID"));
            book(student, seminar, "02T21:30", "02T22:30")
                    .andExpect(jsonPath("$.code").value("OUTSIDE_OPENING_HOURS"));
        }

        @Test
        void tooManyAttendees() throws Exception {
            mvc.perform(post("/api/bookings")
                            .with(student)
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"roomId": %d, "title": "Party", "attendees": 13,
                                     "start": "2027-03-02T10:00:00+01:00", "end": "2027-03-02T11:00:00+01:00"}
                                    """.formatted(seminar)))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("CAPACITY_EXCEEDED"));
        }

        @Test
        void validatesTheRequest() throws Exception {
            mvc.perform(post("/api/bookings")
                            .with(student)
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"title": " ", "attendees": 0, "start": "2027-03-02T10:00:00+01:00"}
                                    """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[*].field")
                            .value(containsInAnyOrder("roomId", "title", "attendees", "end")));
        }

        @Test
        void timesWithoutOffsetAreRejected() throws Exception {
            mvc.perform(post("/api/bookings")
                            .with(student)
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"roomId": %d, "title": "Study", "start": "2027-03-02T10:00:00",
                                     "end": "2027-03-02T11:00:00+01:00"}
                                    """.formatted(seminar)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("start"));
        }

        @Test
        void unknownAndInactiveRooms() throws Exception {
            book(student, 999, "02T10:00", "02T11:00")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ROOM_NOT_FOUND"));

            mvc.perform(delete("/api/admin/rooms/" + seminar).with(admin).with(xsrf()))
                    .andExpect(status().isNoContent());
            book(student, seminar, "02T10:00", "02T11:00")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("ROOM_INACTIVE"));
        }

        @Test
        void requiresLoginAndCsrf() throws Exception {
            mvc.perform(post("/api/bookings").with(xsrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/api/bookings").with(student).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        }
    }

    @Nested
    class Cancel {

        @Test
        void onlyOwnerOrAdminMayCancel() throws Exception {
            long id = bookId(student, seminar, "02T10:00", "02T11:00");

            cancel(otherStudent, id)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("NOT_BOOKING_OWNER"));
            cancel(staff, id).andExpect(status().isForbidden());
            cancel(admin, id).andExpect(status().isNoContent());
        }

        @Test
        void cancellingTwiceIsHarmless() throws Exception {
            long id = bookId(student, seminar, "02T10:00", "02T11:00");
            cancel(student, id).andExpect(status().isNoContent());
            cancel(student, id).andExpect(status().isNoContent());
        }

        @Test
        void runningBookingsCanBeCancelledButEndedOnesCannot() throws Exception {
            long id = bookId(student, seminar, "02T10:00", "02T11:00");
            long other = bookId(student, seminar, "02T12:00", "02T13:00");

            clock.set(Instant.parse("2027-03-02T09:30:00Z")); // 10:30, the first is running
            cancel(student, id).andExpect(status().isNoContent());

            clock.advance(Duration.ofHours(3)); // 13:30, the second has ended
            cancel(student, other)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("BOOKING_ALREADY_ENDED"));
        }

        @Test
        void unknownBooking() throws Exception {
            cancel(student, 999)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("BOOKING_NOT_FOUND"));
        }
    }

    @Nested
    class Mine {

        @Test
        void upcomingAndPastAreSplitAndOnlyShowOwnBookings() throws Exception {
            long cancelled = bookId(student, seminar, "03T10:00", "03T11:00");
            bookId(student, seminar, "04T10:00", "04T11:00");
            bookId(student, seminar, "02T10:00", "02T11:00");
            bookId(otherStudent, seminar, "05T10:00", "05T11:00");
            cancel(student, cancelled).andExpect(status().isNoContent());

            mvc.perform(get("/api/bookings/mine").with(student))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].start", contains("2027-03-02T09:00:00Z", "2027-03-04T09:00:00Z")));

            clock.set(Instant.parse("2027-03-03T12:00:00Z")); // the 2 March booking has ended
            mvc.perform(get("/api/bookings/mine").param("scope", "past").with(student))
                    .andExpect(jsonPath("$[*].start", contains("2027-03-03T09:00:00Z", "2027-03-02T09:00:00Z")))
                    .andExpect(jsonPath("$[0].status").value("CANCELLED"))
                    .andExpect(jsonPath("$[0].cancelledAt").exists());
        }

        @Test
        void unknownScopeIsAValidationError() throws Exception {
            mvc.perform(get("/api/bookings/mine").param("scope", "everything").with(student))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("scope"));
        }
    }

    @Nested
    class RoomDeactivation {

        @Test
        void blockedWhileTheRoomHasUpcomingBookings() throws Exception {
            long id = bookId(student, seminar, "02T10:00", "02T11:00");

            mvc.perform(delete("/api/admin/rooms/" + seminar).with(admin).with(xsrf()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("ROOM_HAS_FUTURE_BOOKINGS"));

            cancel(student, id).andExpect(status().isNoContent());
            mvc.perform(delete("/api/admin/rooms/" + seminar).with(admin).with(xsrf()))
                    .andExpect(status().isNoContent());
        }

        @Test
        void pastBookingsDoNotBlock() throws Exception {
            bookId(student, seminar, "02T10:00", "02T11:00");
            clock.set(Instant.parse("2027-03-02T10:00:00Z")); // 11:00, it has just ended

            mvc.perform(delete("/api/admin/rooms/" + seminar).with(admin).with(xsrf()))
                    .andExpect(status().isNoContent());
        }
    }
}
