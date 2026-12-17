package dev.raumplaner.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.raumplaner.common.config.RaumplanerProperties;
import dev.raumplaner.support.IntegrationTest;
import dev.raumplaner.user.Role;
import dev.raumplaner.user.User;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The seeder is not active in the shared test context, so it is constructed by hand here. */
class DemoDataSeederTest extends IntegrationTest {

    @Autowired
    AuthService authService;

    private DemoDataSeeder seeder(String demoPassword) {
        var properties = new RaumplanerProperties(ZoneId.of("Europe/Berlin"), 4, false, null, true, demoPassword);
        return new DemoDataSeeder(authService, users, properties);
    }

    @Test
    void createsOneUserPerRoleAndIsIdempotent() {
        seeder("demo-password-1").run(null);
        seeder("demo-password-1").run(null);

        assertThat(users.findAll()).extracting(User::getEmail, User::getRole)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("student@example.com", Role.STUDENT),
                        org.assertj.core.groups.Tuple.tuple("staff@example.com", Role.STAFF),
                        org.assertj.core.groups.Tuple.tuple("admin@example.com", Role.ADMIN));
        User admin = users.findByEmail("admin@example.com").orElseThrow();
        assertThat(passwordEncoder.matches("demo-password-1", admin.getPasswordHash())).isTrue();
    }

    @Test
    void refusesToRunWithoutAStrongEnoughPassword() {
        assertThatThrownBy(() -> seeder("").run(null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> seeder(null).run(null)).isInstanceOf(IllegalStateException.class);
        assertThat(users.count()).isZero();
    }
}
