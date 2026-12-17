package dev.raumplaner.auth;

import dev.raumplaner.common.error.ApiException;
import dev.raumplaner.user.Emails;
import dev.raumplaner.user.Role;
import dev.raumplaner.user.User;
import dev.raumplaner.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    /** Self-registration always creates a student. Staff and admins are created by an admin. */
    @Transactional
    public User register(RegisterRequest request) {
        return createUser(request.email(), request.password(), request.displayName(), Role.STUDENT);
    }

    @Transactional
    public User createUser(String email, String rawPassword, String displayName, Role role) {
        String normalized = Emails.normalize(email);
        if (users.existsByEmail(normalized)) {
            throw emailTaken();
        }
        try {
            return users.saveAndFlush(new User(normalized, passwordEncoder.encode(rawPassword), displayName, role));
        } catch (DataIntegrityViolationException e) {
            // Another request registered the same address between the check and the insert.
            throw emailTaken();
        }
    }

    private static ApiException emailTaken() {
        return ApiException.conflict("EMAIL_TAKEN", "An account with this e-mail address already exists");
    }
}
