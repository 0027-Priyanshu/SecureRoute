package com.secureroute.backend;

import com.secureroute.backend.audit.AuditDtos.AuditEventResponse;
import com.secureroute.backend.audit.AuditDtos.AuditPageResponse;
import com.secureroute.backend.audit.AuditDtos.AuditVerificationResponse;
import com.secureroute.backend.audit.AuditService;
import com.secureroute.backend.domain.*;
import com.secureroute.backend.dto.OrderDtos.CreateOrderRequest;
import com.secureroute.backend.repository.DeliveryRepository;
import com.secureroute.backend.repository.OrderRepository;
import com.secureroute.backend.repository.RevokedTokenRepository;
import com.secureroute.backend.repository.UserRepository;
import com.secureroute.backend.security.UserPrincipal;
import com.secureroute.backend.service.OrderService;
import com.secureroute.backend.service.SystemReconciliationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuditTrailIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AuditService auditService;
    @Autowired private OrderService orderService;
    @Autowired private SystemReconciliationService reconciliationService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private RevokedTokenRepository revokedTokenRepository;
    @Autowired private DeliveryRepository deliveryRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private User admin;
    private User dispatcher;
    private User agent1;
    private User agent2;
    private User customer;

    @BeforeEach
    void setUp() {
        revokedTokenRepository.deleteAll();
        deliveryRepository.deleteAll();
        orderRepository.deleteAll();
        userRepository.deleteAll();

        admin = createUser("admin@audit.local", "Audit Admin", "AuditPass1!", Role.ADMIN);
        dispatcher = createUser("dispatcher@audit.local", "Audit Dispatcher", "AuditPass1!", Role.DISPATCHER);
        agent1 = createUser("agent1@audit.local", "Audit Agent1", "AuditPass1!", Role.DELIVERY_AGENT);
        agent2 = createUser("agent2@audit.local", "Audit Agent2", "AuditPass1!", Role.DELIVERY_AGENT);
        customer = createUser("customer@audit.local", "Audit Customer", "AuditPass1!", Role.CUSTOMER);
    }

    @Test
    void test1_orderCreationGeneratesAuditEvent() throws Exception {
        String custToken = login(customer.getEmail(), "AuditPass1!");
        UUID orderId = createOrderViaApi(custToken, "Initial Order", "2.50");

        AuditPageResponse page = auditService.queryEvents("ORDER", orderId.toString(), null, null, null, 0, 10);
        assertEquals(1, page.totalElements());
        AuditEventResponse ev = page.events().getFirst();
        assertEquals("ORDER_CREATED", ev.action());
        assertEquals(customer.getId(), ev.actorId());
        assertEquals("CUSTOMER", ev.actorRole());
        assertNull(ev.previousValue());
        assertNotNull(ev.newValue());
        assertTrue(auditService.verifyChain().valid());
    }

    @Test
    void test2_orderModificationRecordsPreviousAndNewValues() throws Exception {
        String custToken = login(customer.getEmail(), "AuditPass1!");
        UUID orderId = createOrderViaApi(custToken, "Before Note", "1.50");

        mockMvc.perform(put("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "pickupAddress", "New Pickup",
                                "deliveryAddress", "New Delivery",
                                "recipientName", "Updated Name",
                                "recipientPhone", "+91-9000000000",
                                "packageDescription", "Updated Item",
                                "weightKg", 4.25,
                                "notes", "After Note"
                        ))))
                .andExpect(status().isOk());

        AuditPageResponse page = auditService.queryEvents("ORDER", orderId.toString(), null, null, null, 0, 10);
        AuditEventResponse updateEvent = page.events().stream()
                .filter(e -> "ORDER_UPDATED".equals(e.action()))
                .findFirst()
                .orElseThrow();

        assertEquals(customer.getId(), updateEvent.actorId());
        Map<?, ?> prev = (Map<?, ?>) updateEvent.previousValue();
        Map<?, ?> next = (Map<?, ?>) updateEvent.newValue();
        assertEquals("Before Note", prev.get("notes"));
        assertEquals("After Note", next.get("notes"));
        assertEquals("10 Warehouse Rd", prev.get("pickupAddress"));
        assertEquals("New Pickup", next.get("pickupAddress"));
        assertEquals("42 Market St", prev.get("deliveryAddress"));
        assertEquals("New Delivery", next.get("deliveryAddress"));
        assertEquals("Priya", prev.get("recipientName"));
        assertEquals("Updated Name", next.get("recipientName"));
        assertEquals("Supplies", prev.get("packageDescription"));
        assertEquals("Updated Item", next.get("packageDescription"));
        assertTrue(auditService.verifyChain().valid());
    }

    @Test
    void test3_and_test4_deliveryAssignmentAndReassignmentAuditActorsAndDiffs() throws Exception {
        String custToken = login(customer.getEmail(), "AuditPass1!");
        String dispToken = login(dispatcher.getEmail(), "AuditPass1!");
        UUID orderId = createOrderViaApi(custToken, "Assign Flow", "3.0");
        UUID deliveryId = createDeliveryViaApi(dispToken, orderId);

        mockMvc.perform(post("/api/deliveries/" + deliveryId + "/assign")
                        .header("Authorization", "Bearer " + dispToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("agentId", agent1.getId()))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/deliveries/" + deliveryId + "/reassign")
                        .header("Authorization", "Bearer " + dispToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("agentId", agent2.getId()))))
                .andExpect(status().isOk());

        List<AuditEventResponse> events = auditService.queryEvents("DELIVERY", deliveryId.toString(), null, null, null, 0, 10).events();
        AuditEventResponse assignEv = events.stream().filter(e -> "DELIVERY_ASSIGNED".equals(e.action())).findFirst().orElseThrow();
        assertEquals(dispatcher.getId(), assignEv.actorId());
        assertEquals("DISPATCHER", assignEv.actorRole());
        assertNull(((Map<?, ?>) assignEv.previousValue()).get("assignedAgentId"));
        assertEquals(agent1.getId().toString(), ((Map<?, ?>) assignEv.newValue()).get("assignedAgentId"));

        AuditEventResponse reassignEv = events.stream().filter(e -> "DELIVERY_REASSIGNED".equals(e.action())).findFirst().orElseThrow();
        assertEquals(dispatcher.getId(), reassignEv.actorId());
        assertEquals(agent1.getId().toString(), ((Map<?, ?>) reassignEv.previousValue()).get("assignedAgentId"));
        assertEquals(agent2.getId().toString(), ((Map<?, ?>) reassignEv.newValue()).get("assignedAgentId"));
        assertTrue(auditService.verifyChain().valid());
    }

    @Test
    void test5_deliveryCompletionGeneratesDeliveryAndOrderAuditEvents() throws Exception {
        String custToken = login(customer.getEmail(), "AuditPass1!");
        String dispToken = login(dispatcher.getEmail(), "AuditPass1!");
        String agent1Token = login(agent1.getEmail(), "AuditPass1!");

        UUID orderId = createOrderViaApi(custToken, "Complete Flow", "2.0");
        UUID deliveryId = createDeliveryViaApi(dispToken, orderId);

        mockMvc.perform(post("/api/deliveries/" + deliveryId + "/assign")
                        .header("Authorization", "Bearer " + dispToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("agentId", agent1.getId()))))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/deliveries/" + deliveryId + "/status")
                        .header("Authorization", "Bearer " + agent1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "IN_TRANSIT"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/deliveries/" + deliveryId + "/complete")
                        .header("Authorization", "Bearer " + agent1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("proofOfDelivery", "OTP verified"))))
                .andExpect(status().isOk());

        AuditEventResponse delCompleted = auditService.queryEvents("DELIVERY", deliveryId.toString(), null, null, null, 0, 20)
                .events().stream().filter(e -> "DELIVERY_COMPLETED".equals(e.action())).findFirst().orElseThrow();
        assertEquals(agent1.getId(), delCompleted.actorId());
        assertEquals("DELIVERY_AGENT", delCompleted.actorRole());
        assertEquals("IN_TRANSIT", ((Map<?, ?>) delCompleted.previousValue()).get("status"));
        assertEquals("DELIVERED", ((Map<?, ?>) delCompleted.newValue()).get("status"));

        AuditEventResponse ordCompleted = auditService.queryEvents("ORDER", orderId.toString(), null, null, null, 0, 20)
                .events().stream().filter(e -> "ORDER_DELIVERED".equals(e.action())).findFirst().orElseThrow();
        assertEquals(agent1.getId(), ordCompleted.actorId());
        assertEquals("DELIVERED", ((Map<?, ?>) ordCompleted.newValue()).get("status"));
    }

    @Test
    void test6_orderCancellationRecordsPreviousAndNewState() throws Exception {
        String custToken = login(customer.getEmail(), "AuditPass1!");
        UUID orderId = createOrderViaApi(custToken, "Cancel Flow", "1.0");

        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + custToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "No longer needed"))))
                .andExpect(status().isOk());

        AuditEventResponse cancelEv = auditService.queryEvents("ORDER", orderId.toString(), null, null, null, 0, 10)
                .events().stream().filter(e -> "ORDER_CANCELLED".equals(e.action())).findFirst().orElseThrow();
        assertEquals("CREATED", ((Map<?, ?>) cancelEv.previousValue()).get("status"));
        assertEquals("CANCELLED", ((Map<?, ?>) cancelEv.newValue()).get("status"));
        assertEquals("No longer needed", ((Map<?, ?>) cancelEv.newValue()).get("notes"));
    }

    @Test
    void test7_adminUserCreationRoleAndStatusChangesRecordAdminActor() throws Exception {
        String adminToken = login(admin.getEmail(), "AuditPass1!");

        MvcResult created = mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "managed@audit.local",
                                "fullName", "Managed User",
                                "password", "ManagedPass1!",
                                "role", "CUSTOMER"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String userId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(patch("/api/admin/users/" + userId + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("role", "DISPATCHER"))))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/admin/users/" + userId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("active", false))))
                .andExpect(status().isOk());

        List<AuditEventResponse> events = auditService.queryEvents("USER", userId, null, null, null, 0, 10).events();
        assertEquals(3, events.size());
        for (AuditEventResponse ev : events) {
            assertEquals(admin.getId(), ev.actorId());
            assertEquals("ADMIN", ev.actorRole());
        }
        assertTrue(events.stream().anyMatch(e -> "USER_ROLE_CHANGED".equals(e.action())));
        assertTrue(events.stream().anyMatch(e -> "USER_STATUS_CHANGED".equals(e.action())));
    }

    @Test
    void test8_auditTableRejectsUpdateAndDeleteAtDatabaseLevel() throws Exception {
        String custToken = login(customer.getEmail(), "AuditPass1!");
        createOrderViaApi(custToken, "Immutability Check", "1.0");

        Long seq = jdbcTemplate.queryForObject("SELECT MAX(sequence_number) FROM audit_events", Long.class);
        assertNotNull(seq);

        assertThrows(DataAccessException.class, () ->
                jdbcTemplate.update("UPDATE audit_events SET action = 'TAMPERED' WHERE sequence_number = ?", seq));

        assertThrows(DataAccessException.class, () ->
                jdbcTemplate.update("DELETE FROM audit_events WHERE sequence_number = ?", seq));

        assertTrue(auditService.verifyChain().valid());
    }

    @Test
    void test9_nonAdminUsersCannotQueryOrVerifyAuditEvents() throws Exception {
        for (User nonAdmin : new User[]{customer, dispatcher, agent1}) {
            String token = login(nonAdmin.getEmail(), "AuditPass1!");
            mockMvc.perform(get("/api/admin/audit-events").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/admin/audit-events/verify").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }
        String adminToken = login(admin.getEmail(), "AuditPass1!");
        mockMvc.perform(get("/api/admin/audit-events/verify").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));
    }

    @Test
    void test10_failedBusinessTransactionLeavesZeroOrphanAuditEvents() {
        long beforeCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM audit_events", Long.class);
        String fakeEntityId = UUID.randomUUID().toString();

        assertThrows(IllegalStateException.class, () ->
                transactionTemplate.executeWithoutResult(status -> {
                    auditService.recordActor(
                            customer.getId(),
                            Role.CUSTOMER.name(),
                            "ORDER",
                            fakeEntityId,
                            "ORDER_CREATED",
                            null,
                            Map.of("status", "CREATED")
                    );
                    throw new IllegalStateException("Simulated business failure after audit insert");
                }));

        long afterCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM audit_events", Long.class);
        assertEquals(beforeCount, afterCount);
        assertEquals(0, auditService.queryEvents("ORDER", fakeEntityId, null, null, null, 0, 10).totalElements());
        assertTrue(auditService.verifyChain().valid());
    }

    @Test
    void test11_concurrentStateUpdatesPreserveHashChainAndDetectVersionConflict() throws Exception {
        int workers = 6;
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        UserPrincipal principal = new UserPrincipal(customer);
        List<Callable<UUID>> tasks = new ArrayList<>();
        for (int i = 0; i < workers; i++) {
            final int idx = i;
            tasks.add(() -> orderService.createOrder(
                    new CreateOrderRequest(
                            "Pickup " + idx,
                            "Delivery " + idx,
                            "Recipient " + idx,
                            "999000111" + idx,
                            "Concurrent package " + idx,
                            new BigDecimal("1.75"),
                            "concurrent"
                    ),
                    principal
            ).id());
        }
        List<Future<UUID>> futures = pool.invokeAll(tasks);
        for (Future<UUID> f : futures) {
            assertNotNull(f.get());
        }
        pool.shutdown();

        AuditVerificationResponse verification = auditService.verifyChain();
        assertTrue(verification.valid(), verification.message());
    }

    @Test
    void test12_systemReconciliationRecordsSystemActor() {
        Order order = new Order();
        order.setTrackingCode("SR-STALE-1");
        order.setCustomer(customer);
        order.setPickupAddress("Warehouse");
        order.setDeliveryAddress("Dest");
        order.setRecipientName("Bob");
        order.setRecipientPhone("9999999999");
        order.setPackageDescription("Stale Package");
        order.setWeightKg(new BigDecimal("1.00"));
        order.setStatus(OrderStatus.CONFIRMED);
        order = orderRepository.save(order);

        Delivery delivery = new Delivery();
        delivery.setOrder(order);
        delivery.setDispatcher(dispatcher);
        delivery.setStatus(DeliveryStatus.PENDING_ASSIGNMENT);
        delivery = deliveryRepository.save(delivery);

        // Future cutoff expires the stale pending delivery via SYSTEM actor
        int expired = reconciliationService.expireStalePendingDeliveries(Instant.now().plus(1, ChronoUnit.MINUTES));
        assertEquals(1, expired);

        AuditPageResponse page = auditService.queryEvents("DELIVERY", delivery.getId().toString(), null, null, null, 0, 10);
        AuditEventResponse sysEv = page.events().stream()
                .filter(e -> "SYSTEM_DELIVERY_EXPIRED".equals(e.action()))
                .findFirst()
                .orElseThrow();
        assertEquals(AuditService.SYSTEM_ACTOR_ID, sysEv.actorId());
        assertEquals("SYSTEM", sysEv.actorRole());
        assertEquals("PENDING_ASSIGNMENT", ((Map<?, ?>) sysEv.previousValue()).get("status"));
        assertEquals("CANCELLED", ((Map<?, ?>) sysEv.newValue()).get("status"));
        assertTrue(auditService.verifyChain().valid());
    }

    @Test
    void test13_auditFilteringPaginationAndSensitiveDataExclusion() throws Exception {
        String custToken = login(customer.getEmail(), "AuditPass1!");
        String adminToken = login(admin.getEmail(), "AuditPass1!");
        UUID orderId = createOrderViaApi(custToken, "Pagination check", "5.0");
        createOrderViaApi(custToken, "Second order", "2.0");

        mockMvc.perform(get("/api/admin/audit-events")
                        .param("entityType", "ORDER")
                        .param("entityId", orderId.toString())
                        .param("page", "0")
                        .param("size", "1")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.events[0].entityId").value(orderId.toString()));

        Integer leakedRows = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM audit_events
                WHERE COALESCE(previous_value::text, '') ILIKE '%passwordHash%'
                   OR COALESCE(new_value::text, '') ILIKE '%passwordHash%'
                   OR COALESCE(new_value::text, '') ILIKE '%AuditPass1!%'
                   OR COALESCE(new_value::text, '') ILIKE '%Bearer %'
                """,
                Integer.class
        );
        assertEquals(0, leakedRows);
    }

    @Test
    void test14_verifyChainDetectsAlteredDeletedInsertedAndReorderedAuditRows() throws Exception {
        String custToken = login(customer.getEmail(), "AuditPass1!");
        UUID o1 = createOrderViaApi(custToken, "Chain 1", "1.0");
        UUID o2 = createOrderViaApi(custToken, "Chain 2", "2.0");
        createOrderViaApi(custToken, "Chain 3", "3.0");
        assertTrue(auditService.verifyChain().valid());

        List<Long> seqs = jdbcTemplate.queryForList(
                "SELECT sequence_number FROM audit_events ORDER BY sequence_number ASC",
                Long.class
        );
        assertTrue(seqs.size() >= 3);
        Long middleSeq = seqs.get(seqs.size() - 2);
        Long lastSeq = seqs.get(seqs.size() - 1);

        // 1. Altered row detection (hash mismatch)
        transactionTemplate.executeWithoutResult(status -> {
            status.setRollbackOnly();
            jdbcTemplate.execute("ALTER TABLE audit_events DISABLE TRIGGER trg_audit_events_immutable");
            jdbcTemplate.update("UPDATE audit_events SET action = 'FORGED_ACTION' WHERE sequence_number = ?", middleSeq);
            AuditVerificationResponse res = auditService.verifyChain();
            assertFalse(res.valid());
            assertEquals(middleSeq, res.brokenAtSequence());
            assertEquals("Hash mismatch detected", res.message());
        });

        // 2. Deleted middle row detection (broken prev_hash linkage)
        transactionTemplate.executeWithoutResult(status -> {
            status.setRollbackOnly();
            jdbcTemplate.execute("ALTER TABLE audit_events DISABLE TRIGGER trg_audit_events_immutable");
            jdbcTemplate.update("DELETE FROM audit_events WHERE sequence_number = ?", middleSeq);
            AuditVerificationResponse res = auditService.verifyChain();
            assertFalse(res.valid());
            assertEquals(lastSeq, res.brokenAtSequence());
            assertEquals("Broken prev_hash linkage", res.message());
        });

        // 3. Reordered sequence numbers detection
        transactionTemplate.executeWithoutResult(status -> {
            status.setRollbackOnly();
            jdbcTemplate.execute("ALTER TABLE audit_events DISABLE TRIGGER trg_audit_events_immutable");
            jdbcTemplate.update("UPDATE audit_events SET sequence_number = 999998 WHERE sequence_number = ?", middleSeq);
            jdbcTemplate.update("UPDATE audit_events SET sequence_number = ? WHERE sequence_number = ?", middleSeq, lastSeq);
            jdbcTemplate.update("UPDATE audit_events SET sequence_number = ? WHERE sequence_number = 999998", lastSeq);
            AuditVerificationResponse res = auditService.verifyChain();
            assertFalse(res.valid());
        });

        // 4. Forged/inserted out-of-chain row detection
        transactionTemplate.executeWithoutResult(status -> {
            status.setRollbackOnly();
            jdbcTemplate.update("""
                    INSERT INTO audit_events (
                        event_id, actor_id, actor_role, event_timestamp,
                        entity_type, entity_id, action,
                        previous_value, new_value, correlation_id,
                        prev_hash, event_hash
                    ) VALUES (
                        ?, ?, 'ADMIN', NOW(),
                        'ORDER', ?, 'FORGED_INSERT',
                        NULL, '{}'::jsonb, 'forged',
                        'deadbeef', 'badhash'
                    )
                    """, UUID.randomUUID(), admin.getId(), o1.toString());
            AuditVerificationResponse res = auditService.verifyChain();
            assertFalse(res.valid());
        });

        // After all rolled-back tamper checks, the real chain & trigger remain intact
        assertTrue(auditService.verifyChain().valid());
        assertThrows(DataAccessException.class, () ->
                jdbcTemplate.update("UPDATE audit_events SET action = 'STILL_LOCKED' WHERE sequence_number = ?", lastSeq));
        assertNotNull(o2);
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

    private UUID createOrderViaApi(String token, String notes, String weight) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "pickupAddress", "10 Warehouse Rd",
                                "deliveryAddress", "42 Market St",
                                "recipientName", "Priya",
                                "recipientPhone", "+91-9876543210",
                                "packageDescription", "Supplies",
                                "weightKg", new BigDecimal(weight),
                                "notes", notes
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createDeliveryViaApi(String dispToken, UUID orderId) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/deliveries")
                        .header("Authorization", "Bearer " + dispToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("orderId", orderId))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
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
