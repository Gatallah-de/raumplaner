package dev.raumplaner.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.raumplaner.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class LoginThrottleTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2027-03-01T07:00:00Z"));
    private final LoginThrottle throttle = new LoginThrottle(new LoginProperties(5, Duration.ofMinutes(15)), clock);

    private void fail(String email, String ip, int times) {
        for (int i = 0; i < times; i++) {
            throttle.recordFailure(email, ip);
        }
    }

    @Test
    void fourFailuresAreFineTheFifthLocksForFifteenMinutes() {
        fail("sam@example.com", "203.0.113.1", 4);
        assertThat(throttle.lockedFor("sam@example.com", "203.0.113.1")).isEmpty();

        fail("sam@example.com", "203.0.113.1", 1);
        assertThat(throttle.lockedFor("sam@example.com", "203.0.113.1")).contains(Duration.ofMinutes(15));

        clock.advance(Duration.ofMinutes(14));
        assertThat(throttle.lockedFor("sam@example.com", "203.0.113.1")).contains(Duration.ofMinutes(1));
        clock.advance(Duration.ofMinutes(1));
        assertThat(throttle.lockedFor("sam@example.com", "203.0.113.1")).isEmpty();
    }

    @Test
    void anAccountLockHoldsForEveryIp() {
        for (int i = 0; i < 5; i++) {
            throttle.recordFailure("sam@example.com", "203.0.113." + i);
        }
        assertThat(throttle.lockedFor("sam@example.com", "198.51.100.99")).isPresent();
        assertThat(throttle.lockedFor("sophie@example.com", "198.51.100.99")).isEmpty();
    }

    @Test
    void anIpLockHoldsForEveryAccount() {
        for (int i = 0; i < 5; i++) {
            throttle.recordFailure("user" + i + "@example.com", "203.0.113.1");
        }
        assertThat(throttle.lockedFor("someone-else@example.com", "203.0.113.1")).isPresent();
        assertThat(throttle.lockedFor("someone-else@example.com", "203.0.113.2")).isEmpty();
    }

    @Test
    void failuresOlderThanTheWindowAreForgotten() {
        fail("sam@example.com", "203.0.113.1", 4);
        clock.advance(Duration.ofMinutes(15));
        fail("sam@example.com", "203.0.113.1", 4);
        assertThat(throttle.lockedFor("sam@example.com", "203.0.113.1")).isEmpty();
    }

    @Test
    void successResetsTheAccountButNotTheIp() {
        fail("sam@example.com", "203.0.113.1", 4);
        throttle.recordSuccess("sam@example.com");
        fail("sam@example.com", "203.0.113.2", 4);
        assertThat(throttle.lockedFor("sam@example.com", "203.0.113.2")).isEmpty();

        // The first IP has 4 failures left over; logging in elsewhere does not clear them.
        fail("other@example.com", "203.0.113.1", 1);
        assertThat(throttle.lockedFor("new@example.com", "203.0.113.1")).isPresent();
    }

    @Test
    void afterALockTheCountStartsAgain() {
        fail("sam@example.com", "203.0.113.1", 5);
        clock.advance(Duration.ofMinutes(15));
        fail("sam@example.com", "203.0.113.1", 4);
        assertThat(throttle.lockedFor("sam@example.com", "203.0.113.1")).isEmpty();
    }
}
