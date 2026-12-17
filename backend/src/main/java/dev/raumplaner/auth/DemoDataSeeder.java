package dev.raumplaner.auth;

import dev.raumplaner.common.config.RaumplanerProperties;
import dev.raumplaner.user.Role;
import dev.raumplaner.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/**
 * Creates one demo user per role when {@code SEED_DEMO_DATA=true}. The password comes from
 * {@code DEMO_PASSWORD}; it is never logged. Existing users are left alone, so restarts are safe.
 */
@Component
@ConditionalOnBooleanProperty("raumplaner.seed-demo-data")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final AuthService authService;
    private final UserRepository users;
    private final RaumplanerProperties properties;

    public DemoDataSeeder(AuthService authService, UserRepository users, RaumplanerProperties properties) {
        this.authService = authService;
        this.users = users;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        String password = properties.demoPassword();
        if (password == null || password.length() < 10) {
            throw new IllegalStateException("SEED_DEMO_DATA=true requires DEMO_PASSWORD with at least 10 characters");
        }
        seed("student@example.com", "Sam Student", Role.STUDENT, password);
        seed("staff@example.com", "Sophie Staff", Role.STAFF, password);
        seed("admin@example.com", "Alex Admin", Role.ADMIN, password);
    }

    private void seed(String email, String displayName, Role role, String password) {
        if (users.existsByEmail(email)) {
            return;
        }
        authService.createUser(email, password, displayName, role);
        log.info("Created demo user {} ({})", email, role);
    }
}
