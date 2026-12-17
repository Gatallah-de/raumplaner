package dev.raumplaner.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import dev.raumplaner.auth.AuthUser;
import dev.raumplaner.common.error.ApiException;
import dev.raumplaner.room.Room;
import dev.raumplaner.room.RoomRepository;
import dev.raumplaner.room.RoomService;
import dev.raumplaner.room.RoomType;
import dev.raumplaner.support.IntegrationTest;
import dev.raumplaner.user.Role;
import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Requests that really run at the same time against PostgreSQL. Each test starts all threads at
 * once with a latch, so they race for the same rows and constraints.
 */
class BookingConcurrencyTest extends IntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Autowired
    RoomRepository rooms;

    @Autowired
    BookingService bookingService;

    @Autowired
    RoomService roomService;

    @Autowired
    TransactionTemplate transactions;

    private ExecutorService pool;
    private RequestPostProcessor admin;

    @BeforeEach
    void setUp() {
        pool = Executors.newFixedThreadPool(20);
        admin = user(principal(createUser("admin@example.com", "admin password", Role.ADMIN)));
    }

    @AfterEach
    void tearDown() {
        pool.shutdownNow();
    }

    private long room(String name) {
        return rooms.save(new Room(name, "Main", 30, RoomType.SEMINAR, List.of())).getId();
    }

    private MockHttpServletResponse book(RequestPostProcessor who, long roomId, String start, String end)
            throws Exception {
        return mvc.perform(post("/api/bookings")
                        .with(who)
                        .with(xsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomId": %d, "title": "Race", "start": "2027-03-%s:00+01:00",
                                 "end": "2027-03-%s:00+01:00"}
                                """.formatted(roomId, start, end)))
                .andReturn()
                .getResponse();
    }

    private MockHttpServletResponse deactivate(long roomId) throws Exception {
        return mvc.perform(delete("/api/admin/rooms/" + roomId).with(admin).with(xsrf()))
                .andReturn()
                .getResponse();
    }

    /** Runs all tasks at the same moment and returns their results in order. */
    private <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (Callable<T> task : tasks) {
            futures.add(pool.submit(() -> {
                start.await();
                return task.call();
            }));
        }
        start.countDown();
        List<T> results = new ArrayList<>();
        for (Future<T> future : futures) {
            results.add(future.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
        }
        return results;
    }

    private static String code(MockHttpServletResponse response) {
        try {
            String body = response.getContentAsString();
            return body.isEmpty() ? "" : JsonPath.read(body, "$.code");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private long activeBookings(long roomId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM bookings WHERE room_id = ? AND status = 'ACTIVE'", Long.class, roomId);
    }

    @Test
    void twentyUsersBookingTheSameSlotAtOnceGiveExactlyOneBooking() throws Exception {
        long roomId = room("S-1");
        List<Callable<MockHttpServletResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            RequestPostProcessor who = user(principal(createUser("staff" + i + "@example.com", "staff password", Role.STAFF)));
            // Overlapping but not identical times, so the constraint (not an equality check) decides.
            String start = i % 2 == 0 ? "02T10:00" : "02T10:30";
            tasks.add(() -> book(who, roomId, start, "02T11:00"));
        }

        List<MockHttpServletResponse> responses = runTogether(tasks);

        Map<Integer, Long> byStatus = responses.stream()
                .collect(Collectors.groupingBy(MockHttpServletResponse::getStatus, Collectors.counting()));
        assertThat(byStatus).containsOnly(Map.entry(201, 1L), Map.entry(409, 19L));
        for (MockHttpServletResponse r : responses) {
            if (r.getStatus() == 409) {
                assertThat(code(r)).isEqualTo("BOOKING_CONFLICT");
            }
        }
        assertThat(activeBookings(roomId)).isEqualTo(1);
    }

    @Test
    void parallelRequestsCannotExceedTheWeeklyLimit() throws Exception {
        long roomId = room("S-1");
        RequestPostProcessor student = user(principal(createUser("student@example.com", "student password", Role.STUDENT)));
        List<Callable<MockHttpServletResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            // Ten different, non-overlapping slots in the same week.
            String day = "0" + (2 + i / 2);
            String hour = i % 2 == 0 ? "10" : "14";
            tasks.add(() -> book(student, roomId, day + "T" + hour + ":00", day + "T" + hour + ":45"));
        }

        List<MockHttpServletResponse> responses = runTogether(tasks);

        assertThat(responses.stream().filter(r -> r.getStatus() == 201)).hasSize(5);
        assertThat(responses.stream().filter(r -> r.getStatus() == 422).map(BookingConcurrencyTest::code))
                .hasSize(5)
                .containsOnly("WEEKLY_LIMIT_REACHED");
        assertThat(activeBookings(roomId)).isEqualTo(5);
    }

    /** The core invariant: a deactivated room never has an upcoming active booking. */
    @Test
    void deactivationAndBookingRacingForTheSameRoomNeverLeaveAnInactiveRoomWithBookings() throws Exception {
        RequestPostProcessor staff = user(principal(createUser("staff@example.com", "staff password", Role.STAFF)));
        int bookingWon = 0;
        int deactivationWon = 0;
        for (int round = 0; round < 30; round++) {
            long roomId = room("R-" + round);

            List<MockHttpServletResponse> r = runTogether(List.of(
                    () -> book(staff, roomId, "02T10:00", "02T11:00"), () -> deactivate(roomId)));
            MockHttpServletResponse booking = r.get(0);
            MockHttpServletResponse deactivation = r.get(1);

            boolean active = jdbc.queryForObject("SELECT active FROM rooms WHERE id = ?", Boolean.class, roomId);
            if (booking.getStatus() == 201) {
                bookingWon++;
                assertThat(deactivation.getStatus()).as("round %d", round).isEqualTo(409);
                assertThat(code(deactivation)).isEqualTo("ROOM_HAS_FUTURE_BOOKINGS");
                assertThat(active).isTrue();
                assertThat(activeBookings(roomId)).isEqualTo(1);
            } else {
                deactivationWon++;
                assertThat(booking.getStatus()).as("round %d", round).isEqualTo(409);
                assertThat(code(booking)).isEqualTo("ROOM_INACTIVE");
                assertThat(deactivation.getStatus()).isEqualTo(204);
                assertThat(active).isFalse();
                assertThat(activeBookings(roomId)).isZero();
            }
        }
        // Not asserted (timing-dependent), but shown in the test log to see that both orders occurred.
        System.out.printf("deactivation race: booking first %d times, deactivation first %d times%n",
                bookingWon, deactivationWon);
    }

    /**
     * The same race with a fixed order: a booking is in progress (transaction open, room row held
     * with FOR SHARE) when the admin deactivates. The deactivation must wait, then see the booking.
     */
    @Test
    void deactivationWaitsForABookingInProgressAndThenRefuses() throws Exception {
        long roomId = room("S-1");
        AuthUser staff = principal(createUser("staff@example.com", "staff password", Role.STAFF));
        CountDownLatch bookingInserted = new CountDownLatch(1);
        CountDownLatch commitBooking = new CountDownLatch(1);

        Future<?> booking = pool.submit(() -> transactions.executeWithoutResult(tx -> {
            bookingService.create(request(roomId), staff);
            bookingInserted.countDown();
            await(commitBooking);
        }));
        await(bookingInserted);

        Future<?> deactivation = pool.submit(() -> roomService.deactivate(roomId));
        waitUntilBlockedOnLock();
        assertThat(deactivation.isDone()).isFalse();

        commitBooking.countDown();
        booking.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        assertThatThrownBy(() -> deactivation.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                .hasCauseInstanceOf(ApiException.class)
                .cause()
                .satisfies(e -> assertThat(((ApiException) e).getBody().getProperties())
                        .containsEntry("code", "ROOM_HAS_FUTURE_BOOKINGS"));
    }

    /** And the other order: a deactivation is in progress when someone books. */
    @Test
    void bookingWaitsForADeactivationInProgressAndThenRefuses() throws Exception {
        long roomId = room("S-1");
        AuthUser staff = principal(createUser("staff@example.com", "staff password", Role.STAFF));
        CountDownLatch deactivated = new CountDownLatch(1);
        CountDownLatch commitDeactivation = new CountDownLatch(1);

        Future<?> deactivation = pool.submit(() -> transactions.executeWithoutResult(tx -> {
            roomService.deactivate(roomId);
            deactivated.countDown();
            await(commitDeactivation);
        }));
        await(deactivated);

        Future<?> booking = pool.submit(() -> bookingService.create(request(roomId), staff));
        waitUntilBlockedOnLock();
        assertThat(booking.isDone()).isFalse();

        commitDeactivation.countDown();
        deactivation.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        assertThatThrownBy(() -> booking.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                .hasCauseInstanceOf(ApiException.class)
                .cause()
                .satisfies(e -> assertThat(((ApiException) e).getBody().getProperties())
                        .containsEntry("code", "ROOM_INACTIVE"));
        assertThat(activeBookings(roomId)).isZero();
    }

    /** Bookings of the same room at different times only share the room lock: they do not wait. */
    @Test
    void bookingsOfOneRoomDoNotBlockEachOther() throws Exception {
        long roomId = room("S-1");
        AuthUser first = principal(createUser("first@example.com", "staff password", Role.STAFF));
        AuthUser second = principal(createUser("second@example.com", "staff password", Role.STAFF));
        CountDownLatch firstInserted = new CountDownLatch(1);
        CountDownLatch commitFirst = new CountDownLatch(1);

        Future<?> firstBooking = pool.submit(() -> transactions.executeWithoutResult(tx -> {
            bookingService.create(request(roomId), first);
            firstInserted.countDown();
            await(commitFirst);
        }));
        await(firstInserted);

        // Completes while the first transaction is still open.
        bookingService.create(
                new CreateBookingRequest(
                        roomId, "Later", 1, OffsetDateTime.parse("2027-03-02T14:00:00+01:00"),
                        OffsetDateTime.parse("2027-03-02T15:00:00+01:00")),
                second);

        commitFirst.countDown();
        firstBooking.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        assertThat(activeBookings(roomId)).isEqualTo(2);
    }

    private static CreateBookingRequest request(long roomId) {
        return new CreateBookingRequest(
                roomId, "Race", 1, OffsetDateTime.parse("2027-03-02T10:00:00+01:00"),
                OffsetDateTime.parse("2027-03-02T11:00:00+01:00"));
    }

    /** Polls PostgreSQL until some session is waiting for a row lock, instead of sleeping. */
    private void waitUntilBlockedOnLock() throws InterruptedException {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            Long waiting = jdbc.queryForObject(
                    "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND datname = current_database()",
                    Long.class);
            if (waiting != null && waiting > 0) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("No session started waiting for a lock");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
                throw new AssertionError("Timed out waiting for the other thread");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
