package com.example.secureroute.data.model;

public final class AdminModels {
    private AdminModels() {}

    public static class CreateUserRequest {
        public final String email;
        public final String fullName;
        public final String password;
        public final String role;

        public CreateUserRequest(String email, String fullName, String password, String role) {
            this.email = email;
            this.fullName = fullName;
            this.password = password;
            this.role = role;
        }
    }

    public static class UpdateUserStatusRequest {
        public final boolean active;

        public UpdateUserStatusRequest(boolean active) {
            this.active = active;
        }
    }

    public static class UpdateUserRoleRequest {
        public final String role;

        public UpdateUserRoleRequest(String role) {
            this.role = role;
        }
    }

    public static class AdminDashboardSummary {
        public long totalUsers;
        public long activeUsers;
        public long customerCount;
        public long dispatcherCount;
        public long agentCount;
        public long adminCount;
        public long totalOrders;
        public long totalDeliveries;
        public long totalAuditEvents;
    }
}
