package com.secureroute.backend.service;

import com.secureroute.backend.audit.AuditService;
import com.secureroute.backend.domain.RevokedToken;
import com.secureroute.backend.domain.Role;
import com.secureroute.backend.domain.User;
import com.secureroute.backend.dto.AuthDtos.*;
import com.secureroute.backend.repository.RevokedTokenRepository;
import com.secureroute.backend.repository.UserRepository;
import com.secureroute.backend.security.JwtService;
import com.secureroute.backend.security.RateLimitService;
import com.secureroute.backend.security.UserPrincipal;
import io.jsonwebtoken.Claims;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RevokedTokenRepository revokedTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RateLimitService rateLimitService;
    private final AuditService auditService;

    public AuthService(
            UserRepository userRepository,
            RevokedTokenRepository revokedTokenRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            RateLimitService rateLimitService,
            AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.revokedTokenRepository = revokedTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.rateLimitService = rateLimitService;
        this.auditService = auditService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request, String clientIp) {
        String rateKey = "reg:" + clientIp;
        if (!rateLimitService.allowRegisterAttempt(rateKey)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many registration attempts");
        }
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }
        User user = new User();
        user.setEmail(normalizedEmail);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.CUSTOMER);
        user.setActive(true);
        user = userRepository.save(user);

        auditService.recordActor(
                user.getId(),
                user.getRole().name(),
                "USER",
                user.getId().toString(),
                "USER_REGISTERED",
                null,
                UserAdminService.snapshot(user)
        );

        UserPrincipal principal = new UserPrincipal(user);
        String token = jwtService.generateToken(principal);
        return new AuthResponse(token, "Bearer", jwtService.getExpirationMs(), toUserResponse(user));
    }

    public AuthResponse login(LoginRequest request, String clientIp) {
        String normalizedEmail = request.email().trim().toLowerCase();
        String rateKey = "login:" + clientIp + ":" + normalizedEmail;
        if (!rateLimitService.allowLoginAttempt(rateKey)) {
            auditService.recordSecurityEvent(
                    AuditService.SYSTEM_ACTOR_ID,
                    "ANONYMOUS",
                    "AUTH_SESSION",
                    normalizedEmail,
                    "AUTH_RATE_LIMITED",
                    null,
                    Map.of("clientIp", clientIp)
            );
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed login attempts; retry later");
        }
        try {
            Authentication auth = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
            );
            rateLimitService.resetLoginAttempts(rateKey);
            UserPrincipal principal = (UserPrincipal) auth.getPrincipal();
            User user = userRepository.findById(principal.getId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
            String token = jwtService.generateToken(principal);
            return new AuthResponse(token, "Bearer", jwtService.getExpirationMs(), toUserResponse(user));
        } catch (AuthenticationException ex) {
            auditService.recordSecurityEvent(
                    AuditService.SYSTEM_ACTOR_ID,
                    "ANONYMOUS",
                    "AUTH_SESSION",
                    normalizedEmail,
                    "AUTH_LOGIN_FAILED",
                    null,
                    Map.of("reason", "invalid_credentials_or_inactive")
            );
            throw ex;
        }
    }

    @Transactional
    public void logout(String authHeader, UserPrincipal principal) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing bearer token");
        }
        String token = authHeader.substring(7);
        Claims claims = jwtService.parseClaims(token);
        String jti = claims.getId();
        if (jti != null && !revokedTokenRepository.existsByJti(jti)) {
            Instant expiresAt = claims.getExpiration() != null
                    ? claims.getExpiration().toInstant()
                    : Instant.now().plusSeconds(3600);
            revokedTokenRepository.save(new RevokedToken(jti, principal.getId(), expiresAt, Instant.now()));
            auditService.recordAuthenticated(
                    "AUTH_SESSION",
                    jti,
                    "AUTH_LOGOUT",
                    Map.of("revoked", false),
                    Map.of("revoked", true, "userId", principal.getId().toString())
            );
        }
    }

    public UserResponse getCurrentUser(UserPrincipal principal) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        return toUserResponse(user);
    }

    public static UserResponse toUserResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.isActive(),
                user.getCreatedAt()
        );
    }
}
