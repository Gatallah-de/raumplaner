package dev.raumplaner.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Counts failed logins per account (email) and per client IP. After {@code maxFailuresPerAccount}
 * (or {@code maxFailuresPerIp}) failures within {@code lockDuration}, that account (or IP) is locked
 * for {@code lockDuration}; while locked, even the correct password is refused, otherwise the lock
 * would not slow down guessing. The IP limit is higher because a whole campus network can share one
 * address.
 *
 * <p>Per account stops guessing one person's password from many IPs; per IP stops trying many
 * accounts from one IP. A successful login clears the account's counter but not the IP's, so an
 * attacker cannot reset their IP counter by logging into their own account in between.
 *
 * <p>Kept in memory: fine for one backend instance, lost on restart. Several instances would need
 * a shared store (e.g. a database table or Redis). Expired entries are purged as the map grows.
 */
@Component
public class LoginThrottle {

    private static final int PURGE_THRESHOLD = 10_000;

    private record Entry(int failures, Instant firstFailure, Instant lockedUntil) {

        boolean lockedAt(Instant now) {
            return lockedUntil != null && now.isBefore(lockedUntil);
        }
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final LoginProperties properties;
    private final Clock clock;

    public LoginThrottle(LoginProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** How long the account or the IP is still locked (the longer of both), if at all. */
    public Optional<Duration> lockedFor(String email, String ip) {
        Instant now = clock.instant();
        return Stream.of(accountKey(email), ipKey(ip))
                .map(entries::get)
                .filter(e -> e != null && e.lockedAt(now))
                .map(e -> Duration.between(now, e.lockedUntil()))
                .max(Duration::compareTo);
    }

    public void recordFailure(String email, String ip) {
        Instant now = clock.instant();
        if (entries.size() > PURGE_THRESHOLD) {
            purgeExpired(now);
        }
        entries.compute(accountKey(email), (key, entry) -> afterFailure(entry, now, properties.maxFailuresPerAccount()));
        entries.compute(ipKey(ip), (key, entry) -> afterFailure(entry, now, properties.maxFailuresPerIp()));
    }

    public void recordSuccess(String email) {
        entries.remove(accountKey(email));
    }

    /** For tests. */
    public void reset() {
        entries.clear();
    }

    private Entry afterFailure(Entry entry, Instant now, int maxFailures) {
        if (entry != null && entry.lockedAt(now)) {
            return entry; // Locked requests are refused before authenticating; nothing to count.
        }
        boolean fresh = entry == null
                || entry.lockedUntil() != null
                || !now.isBefore(entry.firstFailure().plus(properties.lockDuration()));
        int failures = fresh ? 1 : entry.failures() + 1;
        Instant first = fresh ? now : entry.firstFailure();
        if (failures >= maxFailures) {
            return new Entry(0, now, now.plus(properties.lockDuration()));
        }
        return new Entry(failures, first, null);
    }

    private void purgeExpired(Instant now) {
        Duration window = properties.lockDuration();
        entries.values().removeIf(e -> !e.lockedAt(now) && !now.isBefore(e.firstFailure().plus(window)));
    }

    private static String accountKey(String email) {
        return "account:" + email;
    }

    private static String ipKey(String ip) {
        return "ip:" + ip;
    }
}
