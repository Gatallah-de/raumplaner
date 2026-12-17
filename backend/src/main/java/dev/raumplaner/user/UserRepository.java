package dev.raumplaner.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Expects a normalized address, see {@link Emails#normalize(String)}. */
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
