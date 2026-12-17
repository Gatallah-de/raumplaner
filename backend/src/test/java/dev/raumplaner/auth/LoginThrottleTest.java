package dev.raumplaner.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.raumplaner.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class LoginThrottleTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2027-03-01T07:00:00Z"));
    private final LoginThrottle throttle = new LoginThrottle(new LoginProperties(5, 30, Duration.ofMinutes(15)), clock);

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
    void anIpIsLockedOnlyAfterThirtyFailuresThenForEveryAccount() {
        for (int i = 0; i < 29; i++) {
            throttle.recordFailure("user" + i + "@example.com", "203.0.113.1");
        }
        assertThat(throttle.lockedFor("someone-else@example.com", "203.0.113.1")).isEmpty();

        throttle.recordFailure("user29@example.com", "203.0.113.1");
        assertThat(throttle.lockedFor("someone-else@example.com", "203.0.113.1")).contains(Duration.ofMinutes(15));
        assertThat(throttle.lockedFor("someone-else@example.com", "203.0.113.2")).isEmpty();
    }

    @Test
    void manyPeopleBehindOneIpMistypingTheirPasswordDoNotLockEachOtherOut() {
        // A shared campus IP: 7 people get their password wrong 4 times each (28 failures).
        for (int person = 0; person < 7; person++) {
            fail("person" + person + "@example.com", "203.0.113.1", 4);
        }
        assertThat(throttle.lockedFor("person0@example.com", "203.0.113.1")).isEmpty();
        assertThat(throttle.lockedFor("newcomer@example.com", "203.0.113.1")).isEmpty();
    }

    @Test
    void anAccountIsStillLockedAfterFiveFailuresEvenWhenTheIpIsFarFromItsLimit() {
        fail("sam@example.com", "203.0.113.1", 5);
        assertThat(throttle.lockedFor("sam@example.com", "203.0.113.1")).isPresent();
        assertThat(throttle.lockedFor("sophie@example.com", "203.0.113.1")).isEmpty();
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

        // The first IP keeps its 4 failures; a success does not clear them. 26 more lock it.
        for (int i = 0; i < 26; i++) {
            throttle.recordFailure("user" + i + "@example.com", "203.0.113.1");
        }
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
