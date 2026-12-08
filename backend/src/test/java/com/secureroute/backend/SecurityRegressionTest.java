package com.secureroute.backend;

import com.secureroute.backend.domain.Delivery;
import com.secureroute.backend.domain.DeliveryStatus;
import com.secureroute.backend.domain.Order;
import com.secureroute.backend.domain.OrderStatus;
import com.secureroute.backend.domain.Role;
import com.secureroute.backend.domain.User;
import com.secureroute.backend.repository.DeliveryRepository;
import com.secureroute.backend.repository.OrderRepository;
import com.secureroute.backend.repository.RevokedTokenRepository;
import com.secureroute.backend.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityRegressionTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private com.secureroute.backend.audit.AuditService auditService;
    @Autowired private RevokedTokenRepository revokedTokenRepository;
    @Autowired private DeliveryRepository deliveryRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Value("${secureroute.jwt.secret}")
    private String jwtSecret;

    private User admin;
    private User dispatcher;
    private User agent1;
    private User agent2;
    private User customer1;
    private User customer2;

    @BeforeEach
    void setUp() {
        revokedTokenRepository.deleteAll();
        deliveryRepository.deleteAll();
        orderRepository.deleteAll();
        userRepository.deleteAll();

        admin = createUser("admin@sec.local", "Admin Sec", "StrongPass1!", Role.ADMIN);
        dispatcher = createUser("dispatcher@sec.local", "Dispatcher Sec", "StrongPass1!", Role.DISPATCHER);
        agent1 = createUser("agent1@sec.local", "Agent One", "StrongPass1!", Role.DELIVERY_AGENT);
        agent2 = createUser("agent2@sec.local", "Agent Two", "StrongPass1!", Role.DELIVERY_AGENT);
        customer1 = createUser("cust1@sec.local", "Customer One", "StrongPass1!", Role.CUSTOMER);
        customer2 = createUser("cust2@sec.local", "Customer Two", "StrongPass1!", Role.CUSTOMER);
    }

    @Test
    void unauthenticatedExpiredTamperedAndAlgNoneTokensAreRejected() throws Exception {
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Authentication required"))
                .andExpect(header().exists("X-Request-Id"));

        String expiredToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(customer1.getEmail())
                .claim("uid", customer1.getId().toString())
                .claim("role", Role.CUSTOMER.name())
                .issuedAt(new Date(System.currentTimeMillis() - 120_000))
                .expiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());

        String validToken = login(customer1.getEmail(), "StrongPass1!");
        String tamperedToken = validToken.substring(0, validToken.length() - 4) + "abcd";
        mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized());

        String header = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(("{\"sub\":\"" + customer1.getEmail() + "\"}").getBytes(StandardCharsets.UTF_8));
        String algNoneToken = header + "." + payload + ".";
        mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + algNoneToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesJwtAndDeactivatedUserTokenIsRejected() throws Exception {
        String custToken = login(customer1.getEmail(), "StrongPass1!");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + custToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + custToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + custToken))
                .andExpect(status().isUnauthorized());

        // Deactivate customer2 while holding an active JWT
        String cust2Token = login(customer2.getEmail(), "StrongPass1!");
        String adminToken = login(admin.getEmail(), "StrongPass1!");

        mockMvc.perform(patch("/api/admin/users/" + customer2.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("active", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + cust2Token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void weakPasswordRejectedAndRoleMassAssignmentIgnoredOnRegister() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "weak@sec.local",
                                "fullName", "Weak Pass",
                                "password", "123456"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"));

        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"escalate@sec.local\",\"fullName\":\"Escalator\",\"password\":\"StrongPass1!\",\"role\":\"ADMIN\",\"active\":false}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.user.active").value(true))
                .andReturn();

        String newToken = objectMapper.readTree(reg.getResponse().getContentAsString()).get("token").asText();
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void bruteForceLoginAttemptsTriggerRateLimit429() throws Exception {
        createUser("ratelimit@sec.local", "Rate Limited", "StrongPass1!", Role.CUSTOMER);
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "email", "ratelimit@sec.local",
                                    "password", "WrongPass99!"
                            ))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "ratelimit@sec.local",
                                "password", "WrongPass99!"
                        ))))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void customerOrderOwnershipAndScopedListEnforcedAgainstBolaIdor() throws Exception {
        Order order1 = createOrder(customer1, "SR-CUST1-01");
        Order order2 = createOrder(customer2, "SR-CUST2-01");

        String cust2Token = login(customer2.getEmail(), "StrongPass1!");

        // Customer 2 list returns only Customer 2's order
        mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + cust2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(order2.getId().toString()));

        // Cross-customer GET / PUT / CANCEL blocked with 403
        mockMvc.perform(get("/api/orders/" + order1.getId())
                        .header("Authorization", "Bearer " + cust2Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/orders/" + order1.getId())
                        .header("Authorization", "Bearer " + cust2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "pickupAddress", "Hack",
                                "deliveryAddress", "Hack",
                                "recipientName", "Hack",
                                "recipientPhone", "00000000",
                                "packageDescription", "Hack",
                                "weightKg", 1.0
                        ))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/orders/" + order1.getId() + "/cancel")
                        .header("Authorization", "Bearer " + cust2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "IDOR cancel"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void deliveryAgentOwnershipAndScopedListEnforcedAgainstBolaIdor() throws Exception {
        Order order1 = createOrder(customer1, "SR-DEL1-01");
        Order order2 = createOrder(customer2, "SR-DEL2-01");
        Delivery del1 = createAssignedDelivery(order1, agent1, DeliveryStatus.ASSIGNED);
        Delivery del2 = createAssignedDelivery(order2, agent2, DeliveryStatus.ASSIGNED);

        String agent2Token = login(agent2.getEmail(), "StrongPass1!");

        // Agent 2 list returns only Agent 2's delivery
        mockMvc.perform(get("/api/deliveries").header("Authorization", "Bearer " + agent2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(del2.getId().toString()));

        // Agent 2 cannot read, update status, complete, or fail Agent 1's delivery
        mockMvc.perform(get("/api/deliveries/" + del1.getId())
                        .header("Authorization", "Bearer " + agent2Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/deliveries/" + del1.getId() + "/status")
                        .header("Authorization", "Bearer " + agent2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "IN_TRANSIT"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/deliveries/" + del1.getId() + "/complete")
                        .header("Authorization", "Bearer " + agent2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("proofOfDelivery", "Spoofed"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/deliveries/" + del1.getId() + "/fail")
                        .header("Authorization", "Bearer " + agent2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("failureReason", "Spoofed"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void nonAdminRolesCannotAccessAdminOrAuditEndpoints() throws Exception {
        for (User u : new User[]{customer1, dispatcher, agent1}) {
            String token = login(u.getEmail(), "StrongPass1!");
            mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/admin/audit-events").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/admin/audit-events/verify").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        // Customer cannot create or assign deliveries
        String custToken = login(customer1.getEmail(), "StrongPass1!");
        Order order = createOrder(customer1, "SR-RBAC-01");
        mockMvc.perform(post("/api/deliveries")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("orderId", order.getId()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void deliveryStateMachineRejectsInvalidTransitionsAndDuplicateCompletion() throws Exception {
        Order order = createOrder(customer1, "SR-STATE-01");
        Delivery delivery = createAssignedDelivery(order, agent1, DeliveryStatus.ASSIGNED);
        String agentToken = login(agent1.getEmail(), "StrongPass1!");

        // Cannot complete directly from ASSIGNED (must be PICKED_UP or IN_TRANSIT)
        mockMvc.perform(post("/api/deliveries/" + delivery.getId() + "/complete")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("proofOfDelivery", "Too early"))))
                .andExpect(status().isConflict());

        // Move ASSIGNED -> IN_TRANSIT -> DELIVERED
        mockMvc.perform(patch("/api/deliveries/" + delivery.getId() + "/status")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "IN_TRANSIT"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/deliveries/" + delivery.getId() + "/complete")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("proofOfDelivery", "Signed"))))
                .andExpect(status().isOk());

        // Duplicate completion and backward transition are rejected with 409 Conflict
        mockMvc.perform(post("/api/deliveries/" + delivery.getId() + "/complete")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("proofOfDelivery", "Duplicate"))))
                .andExpect(status().isConflict());

        mockMvc.perform(patch("/api/deliveries/" + delivery.getId() + "/status")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "PENDING_ASSIGNMENT"))))
                .andExpect(status().isConflict());
    }

    @Test
    void injectionMalformedInputAndErrorSanitizationAreEnforced() throws Exception {
        String custToken = login(customer1.getEmail(), "StrongPass1!");

        // Malformed UUID -> sanitized 400 without stack trace or class name
        mockMvc.perform(get("/api/orders/not-a-uuid-or-'OR'1'='1")
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Malformed request payload or parameter"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty())
                .andExpect(content().string(not(containsString("MethodArgumentTypeMismatchException"))))
                .andExpect(content().string(not(containsString("java."))));

        // Unexpected enum -> sanitized 400
        Order order = createOrder(customer1, "SR-ENUM-01");
        Delivery delivery = createAssignedDelivery(order, agent1, DeliveryStatus.ASSIGNED);
        String agentToken = login(agent1.getEmail(), "StrongPass1!");
        mockMvc.perform(patch("/api/deliveries/" + delivery.getId() + "/status")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INVALID_ENUM_VALUE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Malformed request payload or parameter"));

        // Invalid weight -> validation 400
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "pickupAddress", "A",
                                "deliveryAddress", "B",
                                "recipientName", "Bob",
                                "recipientPhone", "99999999",
                                "packageDescription", "'; DROP TABLE orders; --",
                                "weightKg", -5
                        ))))
                .andExpect(status().isBadRequest());

        // SQL injection string in address/description is treated purely as data and tables remain intact
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "pickupAddress", "123 ' OR '1'='1",
                                "deliveryAddress", "456; DROP TABLE orders; --",
                                "recipientName", "Bobby Tables",
                                "recipientPhone", "9999999999",
                                "packageDescription", "Books",
                                "weightKg", 1.5
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pickupAddress").value("123 ' OR '1'='1"));
    }

    @Test
    void securityHeadersCorsAllowlistAndActuatorHardeningVerified() throws Exception {
        // Disallowed Origin is actively rejected by Spring CORS (403) with no Access-Control-Allow-Origin
        mockMvc.perform(get("/actuator/health")
                        .header("Origin", "https://evil.example.com"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Permissions-Policy", containsString("geolocation=()")));

        // Allowed Origin receives exact origin without Allow-Credentials: true and no health details
        mockMvc.perform(get("/actuator/health")
                        .header("Origin", "http://localhost:3000"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"))
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void optimisticLockingRejectsStaleConcurrentOrderUpdate() {
        Order order = createOrder(customer1, "SR-OPT-01");
        Order copy1 = orderRepository.findById(order.getId()).orElseThrow();
        Order copy2 = orderRepository.findById(order.getId()).orElseThrow();

        copy1.setNotes("First writer");
        orderRepository.saveAndFlush(copy1);

        copy2.setNotes("Stale second writer");
        org.junit.jupiter.api.Assertions.assertThrows(
                org.springframework.orm.ObjectOptimisticLockingFailureException.class,
                () -> orderRepository.saveAndFlush(copy2)
        );
    }

    @Test
    void roleDemotionTakesEffectImmediatelyOnExistingJwt() throws Exception {
        User secondAdmin = createUser("admin2@sec.local", "Second Admin", "StrongPass1!", Role.ADMIN);
        String demotedToken = login(secondAdmin.getEmail(), "StrongPass1!");
        String primaryAdminToken = login(admin.getEmail(), "StrongPass1!");

        // Before demotion, token works on admin endpoints
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + demotedToken))
                .andExpect(status().isOk());

        // Primary admin demotes secondAdmin to CUSTOMER
        mockMvc.perform(patch("/api/admin/users/" + secondAdmin.getId() + "/role")
                        .header("Authorization", "Bearer " + primaryAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("role", "CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));

        // Existing JWT issued before demotion is immediately blocked from admin & audit endpoints
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + demotedToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/audit-events").header("Authorization", "Bearer " + demotedToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void jwtMissingJtiAndNonHs256AlgorithmAreRejected() throws Exception {
        String missingJti = Jwts.builder()
                .subject(customer1.getEmail())
                .claim("uid", customer1.getId().toString())
                .claim("role", Role.CUSTOMER.name())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + missingJti))
                .andExpect(status().isUnauthorized());

        String hs384Token = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(customer1.getEmail())
                .claim("uid", customer1.getId().toString())
                .claim("role", Role.CUSTOMER.name())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS384)
                .compact();

        mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + hs384Token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void oversizedProofOfDeliveryAndFailureReasonAreRejectedWith400() throws Exception {
        Order order = createOrder(customer1, "SR-LEN-01");
        Delivery delivery = createAssignedDelivery(order, agent1, DeliveryStatus.IN_TRANSIT);
        String agentToken = login(agent1.getEmail(), "StrongPass1!");
        String oversized = "x".repeat(501);

        mockMvc.perform(post("/api/deliveries/" + delivery.getId() + "/complete")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("proofOfDelivery", oversized))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"));

        mockMvc.perform(post("/api/deliveries/" + delivery.getId() + "/fail")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("failureReason", oversized))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"));
    }

    @Test
    void concurrentRateLimitRequestsEnforceExactThreshold() throws Exception {
        createUser("concurrent-rl@sec.local", "Concurrent RL", "StrongPass1!", Role.CUSTOMER);
        int threads = 10;
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
        java.util.concurrent.CountDownLatch gate = new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<Integer>> results = new java.util.ArrayList<>();
        String payload = objectMapper.writeValueAsString(Map.of(
                "email", "concurrent-rl@sec.local",
                "password", "WrongPass99!"
        ));
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                gate.await();
                return mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                        .andReturn().getResponse().getStatus();
            }));
        }
        gate.countDown();
        int unauthorizedCount = 0;
        int rateLimitedCount = 0;
        for (java.util.concurrent.Future<Integer> f : results) {
            int code = f.get();
            if (code == 401) unauthorizedCount++;
            if (code == 429) rateLimitedCount++;
        }
        pool.shutdown();
        org.junit.jupiter.api.Assertions.assertEquals(5, unauthorizedCount);
        org.junit.jupiter.api.Assertions.assertEquals(5, rateLimitedCount);
    }

    @Test
    void simultaneousDeliveryCompletionAndOrderUpdatesPreserveConsistentAudit() throws Exception {
        Order order = createOrder(customer1, "SR-CONC-01");
        Delivery delivery = createAssignedDelivery(order, agent1, DeliveryStatus.IN_TRANSIT);
        String agentToken = login(agent1.getEmail(), "StrongPass1!");
        String custToken = login(customer1.getEmail(), "StrongPass1!");

        // Simultaneous delivery completion attempts: strictly 1 succeeds (200), others get 409 Conflict
        int workers = 4;
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(workers);
        java.util.concurrent.CountDownLatch gate = new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<Integer>> completionCodes = new java.util.ArrayList<>();
        for (int i = 0; i < workers; i++) {
            final int idx = i;
            completionCodes.add(pool.submit(() -> {
                gate.await();
                return mockMvc.perform(post("/api/deliveries/" + delivery.getId() + "/complete")
                                .header("Authorization", "Bearer " + agentToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of("proofOfDelivery", "Signed-" + idx))))
                        .andReturn().getResponse().getStatus();
            }));
        }
        gate.countDown();
        int okCompletions = 0;
        int conflictCompletions = 0;
        for (java.util.concurrent.Future<Integer> f : completionCodes) {
            int code = f.get();
            if (code == 200) okCompletions++;
            else if (code == 409) conflictCompletions++;
            else org.junit.jupiter.api.Assertions.fail("Unexpected status: " + code);
        }
        org.junit.jupiter.api.Assertions.assertEquals(1, okCompletions);
        org.junit.jupiter.api.Assertions.assertEquals(workers - 1, conflictCompletions);

        long completedAuditCount = auditService.queryEvents("DELIVERY", delivery.getId().toString(), null, null, null, 0, 20)
                .events().stream().filter(e -> "DELIVERY_COMPLETED".equals(e.action())).count();
        org.junit.jupiter.api.Assertions.assertEquals(1L, completedAuditCount);

        // Simultaneous order updates on fresh CREATED order: each returns 200 or 409, audit count equals 200 count
        Order editable = createOrder(customer1, "SR-CONC-02");
        java.util.concurrent.CountDownLatch orderGate = new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<Integer>> orderCodes = new java.util.ArrayList<>();
        for (int i = 0; i < workers; i++) {
            final int idx = i;
            orderCodes.add(pool.submit(() -> {
                orderGate.await();
                return mockMvc.perform(put("/api/orders/" + editable.getId())
                                .header("Authorization", "Bearer " + custToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of(
                                        "pickupAddress", "Pickup " + idx,
                                        "deliveryAddress", "Delivery " + idx,
                                        "recipientName", "Recipient " + idx,
                                        "recipientPhone", "9999999999",
                                        "packageDescription", "Parcel",
                                        "weightKg", 2.0,
                                        "notes", "Update-" + idx
                                ))))
                        .andReturn().getResponse().getStatus();
            }));
        }
        orderGate.countDown();
        int okOrders = 0;
        for (java.util.concurrent.Future<Integer> f : orderCodes) {
            int code = f.get();
            if (code == 200) okOrders++;
            else org.junit.jupiter.api.Assertions.assertEquals(409, code);
        }
        pool.shutdown();

        long orderAuditCount = auditService.queryEvents("ORDER", editable.getId().toString(), null, null, null, 0, 20)
                .events().stream().filter(e -> "ORDER_UPDATED".equals(e.action())).count();
        org.junit.jupiter.api.Assertions.assertEquals(okOrders, orderAuditCount);
        org.junit.jupiter.api.Assertions.assertTrue(auditService.verifyChain().valid());
    }

    private User createUser(String email, String fullName, String rawPassword, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setFullName(fullName);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setRole(role);
        u.setActive(true);
        return userRepository.save(u);
    }

    private Order createOrder(User customer, String trackingCode) {
        Order o = new Order();
        o.setTrackingCode(trackingCode);
        o.setCustomer(customer);
        o.setPickupAddress("Pickup St 1");
        o.setDeliveryAddress("Delivery Ave 2");
        o.setRecipientName("Recipient");
        o.setRecipientPhone("9999999999");
        o.setPackageDescription("Parcel");
        o.setWeightKg(new BigDecimal("2.00"));
        o.setStatus(OrderStatus.CREATED);
        return orderRepository.save(o);
    }

    private Delivery createAssignedDelivery(Order order, User agent, DeliveryStatus status) {
        Delivery d = new Delivery();
        d.setOrder(order);
        d.setDispatcher(dispatcher);
        d.setAssignedAgent(agent);
        d.setStatus(status);
        return deliveryRepository.save(d);
    }

    private String login(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return json.get("token").asText();
    }
}
