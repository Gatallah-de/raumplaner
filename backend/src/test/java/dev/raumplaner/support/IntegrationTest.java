package dev.raumplaner.support;

import dev.raumplaner.TestcontainersConfiguration;
import dev.raumplaner.auth.AuthUser;
import dev.raumplaner.auth.LoginThrottle;
import dev.raumplaner.user.Role;
import dev.raumplaner.user.User;
import dev.raumplaner.user.UserRepository;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Base class for tests against the full application and a real PostgreSQL. All subclasses share
 * one Spring context and one database container; every table except reference data seeded by
 * migrations (see KEEP_TABLES) is emptied before each test.
 */
@SpringBootTest(properties = "raumplaner.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class})
public abstract class IntegrationTest {

    /**
     * "Now" at the start of every test: Monday 1 March 2027, 08:00 in Berlin (CET, UTC+1). Fixed so
     * that rules like "not in the past" and the weekly limit behave the same on every run.
     */
    public static final Instant NOW = Instant.parse("2027-03-01T07:00:00Z");

    /** Filled by Flyway migrations, not by tests. */
    private static final String KEEP_TABLES = "'flyway_schema_history', 'equipment'";

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected UserRepository users;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected MutableClock clock;

    @Autowired
    protected LoginThrottle loginThrottle;

    @BeforeEach
    void cleanDatabase() {
        clock.set(NOW);
        loginThrottle.reset();
        String tables = jdbc.queryForObject(
                """
                SELECT string_agg(format('%%I', tablename), ', ')
                FROM pg_tables
                WHERE schemaname = 'public' AND tablename NOT IN (%s)
                """.formatted(KEEP_TABLES),
                String.class);
        if (tables != null) {
            jdbc.execute("TRUNCATE " + tables + " RESTART IDENTITY CASCADE");
        }
    }

    protected User createUser(String email, String password, Role role) {
        return users.saveAndFlush(new User(email, passwordEncoder.encode(password), "Test " + role, role));
    }

    /**
     * Sends a CSRF token the way the frontend does: same value in the XSRF-TOKEN cookie and the
     * X-XSRF-TOKEN header. Used instead of Spring Security's {@code csrf()} test helper, which
     * replaces the shared CSRF repository and would hide the production cookie behaviour.
     */
    protected static RequestPostProcessor xsrf() {
        return request -> {
            String token = UUID.randomUUID().toString();
            List<Cookie> cookies = new ArrayList<>();
            if (request.getCookies() != null) {
                cookies.addAll(Arrays.asList(request.getCookies()));
            }
            cookies.add(new Cookie("XSRF-TOKEN", token));
            request.setCookies(cookies.toArray(Cookie[]::new));
            request.addHeader("X-XSRF-TOKEN", token);
            return request;
        };
    }

    /**
     * Inserts an active booking directly, bypassing the booking rules (times with offset, e.g.
     * "2027-03-02T10:00+01:00"). The database constraints still apply.
     */
    protected long insertBooking(long roomId, User user, String title, String start, String end) {
        return jdbc.queryForObject(
                """
                INSERT INTO bookings (room_id, user_id, title, attendees, start_at, end_at)
                VALUES (?, ?, ?, 1, ?::timestamptz, ?::timestamptz) RETURNING id
                """,
                Long.class, roomId, user.getId(), title, start, end);
    }

    protected AuthUser principal(User user) {
        return AuthUser.from(user);
    }
}
