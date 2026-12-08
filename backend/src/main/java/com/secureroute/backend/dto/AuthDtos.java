package com.secureroute.backend.dto;

import com.secureroute.backend.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {

    public static final String PASSWORD_POLICY_REGEX =
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{10,100}$";

    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @NotBlank
            @Pattern(
                    regexp = PASSWORD_POLICY_REGEX,
                    message = "Password must be 10-100 chars and include upper, lower, digit, and special character"
            )
            String password
    ) {}

    public record LoginRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(max = 100) String password
    ) {}

    public record UserResponse(
            UUID id,
            String email,
            String fullName,
            Role role,
            boolean active,
            Instant createdAt
    ) {}

    public record AuthResponse(
            String token,
            String tokenType,
            long expiresInMs,
            UserResponse user
    ) {}
}
