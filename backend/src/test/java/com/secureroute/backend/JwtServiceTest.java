package com.secureroute.backend;

import com.secureroute.backend.config.JwtProperties;
import com.secureroute.backend.domain.Role;
import com.secureroute.backend.domain.User;
import com.secureroute.backend.security.JwtService;
import com.secureroute.backend.security.UserPrincipal;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JwtServiceTest {

    @Test
    void generateAndParseTokenRoundTrip() {
        JwtService jwtService = new JwtService(
                new JwtProperties("unit-test-secret-key-at-least-32-bytes-long", 60_000L)
        );
        User user = new User();
        UUID id = UUID.randomUUID();
        user.setId(id);
        user.setEmail("alice@secureroute.local");
        user.setFullName("Alice");
        user.setPasswordHash("hashed");
        user.setRole(Role.CUSTOMER);
        user.setActive(true);

        String token = jwtService.generateToken(new UserPrincipal(user));
        assertEquals("alice@secureroute.local", jwtService.extractEmail(token));
        assertEquals(id, jwtService.extractUserId(token));
    }
}
