package dev.raumplaner.auth;

import dev.raumplaner.common.validation.MaxUtf8Bytes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(@NotBlank @Size(max = 254) String email, @NotBlank @MaxUtf8Bytes(72) String password) {

    public LoginRequest {
        email = email == null ? null : email.trim();
    }
}
