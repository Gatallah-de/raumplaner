package dev.raumplaner.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.raumplaner.auth.AuthUser;
import dev.raumplaner.common.config.RaumplanerProperties;
import dev.raumplaner.common.error.ApiException;
import dev.raumplaner.room.Room;
import dev.raumplaner.room.RoomType;
import dev.raumplaner.support.MutableClock;
import dev.raumplaner.user.Role;
import dev.raumplaner.user.User;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The booking rules without Spring or a database. Several cases come from the earlier project. */
class BookingRulesTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    /** Monday 1 March 2027, 08:00 in Berlin. */
    private final MutableClock clock = new MutableClock(Instant.parse("2027-03-01T07:00:00Z"));

    private final BookingRules rules = new BookingRules(
            new RaumplanerProperties(
                    BERLIN,
                    4,
                    false,
                    new RaumplanerProperties.Booking(
                            LocalTime.of(7, 0), LocalTime.of(22, 0), 15, Duration.ofHours(4), 5, 20),
                    false,
                    null),
            clock);

    /** Campus time, e.g. "2027-03-02T10:00" (CET in March before the switch, CEST after). */
    private static Instant berlin(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(BERLIN).toInstant();
    }

    private static void assertCode(ThrowingCallable call, String code) {
        assertThatThrownBy(call)
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getBody().getProperties()).containsEntry("code", code));
    }

    @Nested
    class Times {

        @Test
        void acceptsANormalBooking() {
            assertThatCode(() -> rules.checkTimes(berlin("2027-03-02T10:00"), berlin("2027-03-02T11:30")))
                    .doesNotThrowAnyException();
        }

        @Test
        void endMustBeAfterStart() {
            assertCode(() -> rules.checkTimes(berlin("2027-03-02T10:00"), berlin("2027-03-02T10:00")), "VALIDATION_FAILED");
            assertCode(() -> rules.checkTimes(berlin("2027-03-02T11:00"), berlin("2027-03-02T10:00")), "VALIDATION_FAILED");
        }

        @Test
        void mayNotStartInThePast() {
            clock.set(berlin("2027-03-02T10:05"));
            assertCode(() -> rules.checkTimes(berlin("2027-03-02T10:00"), berlin("2027-03-02T11:00")), "BOOKING_IN_PAST");
            assertThatCode(() -> rules.checkTimes(berlin("2027-03-02T10:15"), berlin("2027-03-02T11:00")))
                    .doesNotThrowAnyException();
        }

        @Test
        void exactlyFourHoursIsAllowedButNotMore() {
            assertThatCode(() -> rules.checkTimes(berlin("2027-03-02T10:00"), berlin("2027-03-02T14:00")))
                    .doesNotThrowAnyException();
            assertCode(() -> rules.checkTimes(berlin("2027-03-02T10:00"), berlin("2027-03-02T14:15")), "BOOKING_TOO_LONG");
        }

        @ParameterizedTest(name = "{0} to {1}")
        @CsvSource({"2027-03-02T10:05, 2027-03-02T11:00", "2027-03-02T10:00, 2027-03-02T10:50"})
        void mustBeOnTheFifteenMinuteGrid(String start, String end) {
            assertCode(() -> rules.checkTimes(berlin(start), berlin(end)), "BOOKING_OFF_GRID");
        }

        @Test
        void secondsAreOffGrid() {
            Instant start = berlin("2027-03-02T10:00").plusSeconds(1);
            assertCode(() -> rules.checkTimes(start, berlin("2027-03-02T11:00")), "BOOKING_OFF_GRID");
        }

        @ParameterizedTest(name = "{0} to {1}")
        @CsvSource({
            "2027-03-02T06:45, 2027-03-02T08:00", // starts before 07:00
            "2027-03-02T21:00, 2027-03-02T22:15", // ends after 22:00
            "2027-03-02T23:00, 2027-03-03T01:00" // over midnight
        })
        void mustBeWithinOpeningHours(String start, String end) {
            assertCode(() -> rules.checkTimes(berlin(start), berlin(end)), "OUTSIDE_OPENING_HOURS");
        }

        @Test
        void openingHoursAreCampusTimeEvenWhenTheRequestUsesAnotherOffset() {
            // 06:30 UTC on 2 March is 07:30 in Berlin: inside opening hours.
            Instant start = OffsetDateTime.parse("2027-03-02T06:30:00Z").toInstant();
            assertThatCode(() -> rules.checkTimes(start, start.plus(Duration.ofHours(1)))).doesNotThrowAnyException();
        }

        @Test
        void openingHoursFollowDaylightSavingTime() {
            // 28 March 2027 Berlin switches to CEST (UTC+2): 07:00 local is 05:00 UTC.
            assertThatCode(() -> rules.checkTimes(
                            Instant.parse("2027-03-29T05:00:00Z"), Instant.parse("2027-03-29T06:00:00Z")))
                    .doesNotThrowAnyException();
            assertCode(
                    () -> rules.checkTimes(Instant.parse("2027-03-29T04:45:00Z"), Instant.parse("2027-03-29T06:00:00Z")),
                    "OUTSIDE_OPENING_HOURS");
        }
    }

    @Nested
    class RoomAndRole {

        private final Room seminar = new Room("S-1", "Main", 10, RoomType.SEMINAR, List.of());
        private final Room lecture = new Room("L-1", "Main", 100, RoomType.LECTURE, List.of());

        private AuthUser user(Role role) {
            return AuthUser.from(new User(role + "@example.com", "hash", "Test", role));
        }

        @Test
        void attendeesMustFitTheRoom() {
            assertThatCode(() -> rules.checkRoom(seminar, user(Role.STAFF), 10)).doesNotThrowAnyException();
            assertCode(() -> rules.checkRoom(seminar, user(Role.STAFF), 11), "CAPACITY_EXCEEDED");
        }

        @Test
        void studentsMayOnlyBookSeminarRooms() {
            assertThatCode(() -> rules.checkRoom(seminar, user(Role.STUDENT), 5)).doesNotThrowAnyException();
            assertCode(() -> rules.checkRoom(lecture, user(Role.STUDENT), 5), "ROOM_TYPE_NOT_ALLOWED");
            assertThatCode(() -> rules.checkRoom(lecture, user(Role.STAFF), 5)).doesNotThrowAnyException();
            assertThatCode(() -> rules.checkRoom(lecture, user(Role.ADMIN), 5)).doesNotThrowAnyException();
        }

        @ParameterizedTest(name = "{0}: limit {1}")
        @CsvSource({"STUDENT, 5", "STAFF, 20"})
        void weeklyLimitPerRole(Role role, int limit) {
            assertThatCode(() -> rules.checkWeeklyLimit(user(role), limit - 1)).doesNotThrowAnyException();
            assertCode(() -> rules.checkWeeklyLimit(user(role), limit), "WEEKLY_LIMIT_REACHED");
        }

        @Test
        void adminsHaveNoWeeklyLimit() {
            assertThatCode(() -> rules.checkWeeklyLimit(user(Role.ADMIN), 10_000)).doesNotThrowAnyException();
        }
    }

    @Nested
    class CampusWeek {

        @Test
        void runsFromMondayToMondayInCampusTime() {
            BookingRules.Week week = rules.campusWeek(berlin("2027-03-04T12:00"));
            assertThat(week.from()).isEqualTo(berlin("2027-03-01T00:00"));
            assertThat(week.to()).isEqualTo(berlin("2027-03-08T00:00"));
        }

        @Test
        void mondayJustAfterMidnightCampusTimeStartsTheNewWeek() {
            // 00:30 Monday in Berlin is still Sunday in UTC; the campus week decides.
            BookingRules.Week week = rules.campusWeek(berlin("2027-03-08T00:30"));
            assertThat(week.from()).isEqualTo(berlin("2027-03-08T00:00"));
        }

        @Test
        void aWeekWithTheDaylightSavingSwitchIsOneHourShorter() {
            BookingRules.Week week = rules.campusWeek(berlin("2027-03-25T12:00"));
            assertThat(Duration.between(week.from(), week.to())).isEqualTo(Duration.ofDays(7).minusHours(1));
        }
    }
}
