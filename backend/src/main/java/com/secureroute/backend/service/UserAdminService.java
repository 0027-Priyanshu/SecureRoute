package com.secureroute.backend.service;

import com.secureroute.backend.audit.AuditService;
import com.secureroute.backend.domain.Role;
import com.secureroute.backend.domain.User;
import com.secureroute.backend.dto.AdminDtos.*;
import com.secureroute.backend.dto.AuthDtos.UserResponse;
import com.secureroute.backend.dto.PageResult;
import com.secureroute.backend.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Service
public class UserAdminService {

    private static final int MAX_PAGE_SIZE = 50;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final NamedParameterJdbcTemplate jdbc;

    public UserAdminService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            NamedParameterJdbcTemplate jdbc
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listUsers(int page, int size) {
        PageRequest pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(Math.max(1, size), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        return userRepository.findAll(pageable).getContent().stream()
                .map(AuthService::toUserResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResult<UserResponse> listUsersPaged(Role role, Boolean active, String search, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (role != null) {
                predicates.add(cb.equal(root.get("role"), role));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(root.get("fullName")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<User> result = userRepository.findAll(spec, pageable);
        List<UserResponse> items = result.getContent().stream()
                .map(AuthService::toUserResponse)
                .toList();
        return new PageResult<>(items, safePage, safeSize, result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AdminDashboardSummary getDashboardSummary() {
        return jdbc.getJdbcOperations().queryForObject(
                """
                SELECT
                    (SELECT COUNT(*) FROM users) AS total_users,
                    (SELECT COUNT(*) FROM users WHERE active = true) AS active_users,
                    (SELECT COUNT(*) FROM users WHERE role = 'CUSTOMER') AS customer_count,
                    (SELECT COUNT(*) FROM users WHERE role = 'DISPATCHER') AS dispatcher_count,
                    (SELECT COUNT(*) FROM users WHERE role = 'DELIVERY_AGENT') AS agent_count,
                    (SELECT COUNT(*) FROM users WHERE role = 'ADMIN') AS admin_count,
                    (SELECT COUNT(*) FROM orders) AS total_orders,
                    (SELECT COUNT(*) FROM deliveries) AS total_deliveries,
                    (SELECT COUNT(*) FROM audit_events) AS total_audit_events
                """,
                (rs, rowNum) -> new AdminDashboardSummary(
                        rs.getLong("total_users"),
                        rs.getLong("active_users"),
                        rs.getLong("customer_count"),
                        rs.getLong("dispatcher_count"),
                        rs.getLong("agent_count"),
                        rs.getLong("admin_count"),
                        rs.getLong("total_orders"),
                        rs.getLong("total_deliveries"),
                        rs.getLong("total_audit_events")
                )
        );
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }
        User user = new User();
        user.setEmail(normalizedEmail);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(request.role());
        user.setActive(true);
        user = userRepository.save(user);

        auditService.recordAuthenticated(
                "USER",
                user.getId().toString(),
                "USER_CREATED",
                null,
                snapshot(user)
        );
        return AuthService.toUserResponse(user);
    }

    @Transactional
    public UserResponse updateUserStatus(UUID userId, UpdateUserStatusRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        Map<String, Object> prev = snapshot(user);
        user.setActive(request.active());
        user = userRepository.save(user);

        auditService.recordAuthenticated(
                "USER",
                user.getId().toString(),
                "USER_STATUS_CHANGED",
                prev,
                snapshot(user)
        );
        return AuthService.toUserResponse(user);
    }

    @Transactional
    public UserResponse updateUserRole(UUID userId, UpdateUserRoleRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        Map<String, Object> prev = snapshot(user);
        user.setRole(request.role());
        user = userRepository.save(user);

        auditService.recordAuthenticated(
                "USER",
                user.getId().toString(),
                "USER_ROLE_CHANGED",
                prev,
                snapshot(user)
        );
        return AuthService.toUserResponse(user);
    }

    public static Map<String, Object> snapshot(User user) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", user.getId().toString());
        map.put("role", user.getRole().name());
        map.put("active", user.isActive());
        return map;
    }
}
