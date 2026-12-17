package dev.raumplaner.user;

/** Public view of a user. Never contains the password hash. */
public record UserResponse(Long id, String email, String displayName, Role role) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole());
    }
}
