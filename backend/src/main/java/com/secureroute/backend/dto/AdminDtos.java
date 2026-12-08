package com.secureroute.backend.dto;

import com.secureroute.backend.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class AdminDtos {

    private AdminDtos() {}

    public record CreateUserRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @NotBlank @Size(min = 6, max = 100) String password,
            @NotNull Role role
    ) {}

    public record UpdateUserStatusRequest(
            @NotNull Boolean active
    ) {}

    public record UpdateUserRoleRequest(
            @NotNull Role role
    ) {}
}
