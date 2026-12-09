package com.secureroute.backend.dto;

import com.secureroute.backend.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AdminDtos {

    private AdminDtos() {}

    public record CreateUserRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @NotBlank
            @Pattern(
                    regexp = AuthDtos.PASSWORD_POLICY_REGEX,
                    message = "Password must be 10-100 chars and include upper, lower, digit, and special character"
            )
            String password,
            @NotNull Role role
    ) {}

    public record UpdateUserStatusRequest(
            @NotNull Boolean active
    ) {}

    public record UpdateUserRoleRequest(
            @NotNull Role role
    ) {}

    public record AdminDashboardSummary(
            long totalUsers,
            long activeUsers,
            long customerCount,
            long dispatcherCount,
            long agentCount,
            long adminCount,
            long totalOrders,
            long totalDeliveries,
            long totalAuditEvents
    ) {}
}
