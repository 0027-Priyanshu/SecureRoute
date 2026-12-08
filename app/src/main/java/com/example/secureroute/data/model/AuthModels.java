package com.example.secureroute.data.model;

public final class AuthModels {
    private AuthModels() {}

    public static class LoginRequest {
        public final String email;
        public final String password;

        public LoginRequest(String email, String password) {
            this.email = email;
            this.password = password;
        }
    }

    public static class RegisterRequest {
        public final String email;
        public final String fullName;
        public final String password;

        public RegisterRequest(String email, String fullName, String password) {
            this.email = email;
            this.fullName = fullName;
            this.password = password;
        }
    }

    public static class UserDto {
        public String id;
        public String email;
        public String fullName;
        public String role;
        public boolean active;
        public String createdAt;
    }

    public static class AuthResponse {
        public String token;
        public String tokenType;
        public long expiresInMs;
        public UserDto user;
    }
}
