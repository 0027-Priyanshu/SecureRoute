package com.secureroute.backend;

import com.secureroute.backend.domain.Role;
import com.secureroute.backend.domain.User;
import com.secureroute.backend.repository.DeliveryRepository;
import com.secureroute.backend.repository.OrderRepository;
import com.secureroute.backend.repository.RevokedTokenRepository;
import com.secureroute.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductWorkflowAndOptimizationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RevokedTokenRepository revokedTokenRepository;
    @Autowired private DeliveryRepository deliveryRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private User admin;
    private User dispatcher;
    private User agent1;
    private User agent2;
    private User inactiveAgent;
    private User customer1;
    private User customer2;

    @BeforeEach
    void setUp() {
        revokedTokenRepository.deleteAll();
        deliveryRepository.deleteAll();
        orderRepository.deleteAll();
        userRepository.deleteAll();

        admin = createUser("admin@prod.local", "Admin Prod", "Password123!", Role.ADMIN, true);
        dispatcher = createUser("dispatcher@prod.local", "Dispatcher Prod", "Password123!", Role.DISPATCHER, true);
        agent1 = createUser("agent1@prod.local", "Agent Alpha", "Password123!", Role.DELIVERY_AGENT, true);
        agent2 = createUser("agent2@prod.local", "Agent Beta", "Password123!", Role.DELIVERY_AGENT, true);
        inactiveAgent = createUser("agent3@prod.local", "Agent Inactive", "Password123!", Role.DELIVERY_AGENT, false);
        customer1 = createUser("cust1@prod.local", "Customer One", "Password123!", Role.CUSTOMER, true);
        customer2 = createUser("cust2@prod.local", "Customer Two", "Password123!", Role.CUSTOMER, true);
    }

    @Test
    void customerOrderSearchSummaryTimelineAndBolaIsolation() throws Exception {
        String cust1Token = login("cust1@prod.local", "Password123!");
        String cust2Token = login("cust2@prod.local", "Password123!");
        String dispToken = login("dispatcher@prod.local", "Password123!");
        String agent1Token = login("agent1@prod.local", "Password123!");

        UUID o1 = createOrder(cust1Token, "Neha Verma", "Medical Cold Kit", "2.5");
        UUID o2 = createOrder(cust1Token, "Vikram Rao", "Optical Sensor", "1.5");
        UUID o3 = createOrder(cust2Token, "Other Customer Recipient", "Private Docs", "0.8");

        // Customer 1 updates o2 while CREATED
        mockMvc.perform(put("/api/orders/" + o2)
                        .header("Authorization", "Bearer " + cust1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "pickupAddress", "15 Hub St",
                                "deliveryAddress", "99 Updated Blvd",
                                "recipientName", "Vikram Rao",
                                "recipientPhone", "+91-9888877777",
                                "packageDescription", "Updated Optical Sensor",
                                "weightKg", 1.8,
                                "notes", "Fragile update"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryAddress").value("99 Updated Blvd"))
                .andExpect(jsonPath("$.packageDescription").value("Updated Optical Sensor"));

        // Customer 2 cannot read or update Customer 1's order
        mockMvc.perform(get("/api/orders/" + o1)
                        .header("Authorization", "Bearer " + cust2Token))
                .andExpect(status().isForbidden());

        // Move o1 through PICKED_UP -> IN_TRANSIT -> DELIVERED
        UUID d1 = createDelivery(dispToken, o1);
        mockMvc.perform(post("/api/deliveries/" + d1 + "/assign")
                        .header("Authorization", "Bearer " + dispToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("agentId", agent1.getId()))))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/deliveries/" + d1 + "/status")
                        .header("Authorization", "Bearer " + agent1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "PICKED_UP"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pickedUpAt").isNotEmpty());

        mockMvc.perform(patch("/api/deliveries/" + d1 + "/status")
                        .header("Authorization", "Bearer " + agent1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "IN_TRANSIT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pickedUpAt").isNotEmpty())
                .andExpect(jsonPath("$.inTransitAt").isNotEmpty());

        mockMvc.perform(post("/api/deliveries/" + d1 + "/complete")
                        .header("Authorization", "Bearer " + agent1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("proofOfDelivery", "Signed by Neha"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        // Customer 1 sees embedded delivery summary + truthful timeline on GET /api/orders/{id}
        mockMvc.perform(get("/api/orders/" + o1)
                        .header("Authorization", "Bearer " + cust1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.delivery.id").value(d1.toString()))
                .andExpect(jsonPath("$.delivery.status").value("DELIVERED"))
                .andExpect(jsonPath("$.delivery.assignedAgentName").value("Agent Alpha"))
                .andExpect(jsonPath("$.delivery.pickedUpAt").isNotEmpty())
                .andExpect(jsonPath("$.delivery.inTransitAt").isNotEmpty())
                .andExpect(jsonPath("$.delivery.completedAt").isNotEmpty())
                .andExpect(jsonPath("$.delivery.proofOfDelivery").value("Signed by Neha"));

        // Customer 1 paged search & summary isolation (never sees o3)
        mockMvc.perform(get("/api/orders/paged")
                        .param("search", "Optical")
                        .param("size", "999")
                        .header("Authorization", "Bearer " + cust1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(o2.toString()));

        mockMvc.perform(get("/api/orders/summary")
                        .header("Authorization", "Bearer " + cust1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrders").value(2))
                .andExpect(jsonPath("$.deliveredCount").value(1))
                .andExpect(jsonPath("$.createdCount").value(1));

        // Dispatcher unassigned queue includes o2 & o3 (CREATED with no delivery), excludes o1
        mockMvc.perform(get("/api/orders/paged")
                        .param("unassignedOnly", "true")
                        .header("Authorization", "Bearer " + dispToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[*].id", containsInAnyOrder(o2.toString(), o3.toString())));
    }

    @Test
    void dispatcherAgentsWorkloadDeliverySummaryAndPaging() throws Exception {
        String cust1Token = login("cust1@prod.local", "Password123!");
        String dispToken = login("dispatcher@prod.local", "Password123!");
        String agent1Token = login("agent1@prod.local", "Password123!");

        UUID o1 = createOrder(cust1Token, "Rec A", "Cargo A", "1.0");
        UUID o2 = createOrder(cust1Token, "Rec B", "Cargo B", "2.0");
        UUID d1 = createDelivery(dispToken, o1);
        UUID d2 = createDelivery(dispToken, o2);

        // Assign d1 -> agent1 (active), d2 -> agent2 then fail d2 so agent2 active count drops to 0
        mockMvc.perform(post("/api/deliveries/" + d1 + "/assign")
                        .header("Authorization", "Bearer " + dispToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("agentId", agent1.getId()))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/deliveries/" + d2 + "/assign")
                        .header("Authorization", "Bearer " + dispToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("agentId", agent2.getId()))))
                .andExpect(status().isOk());

        String agent2Token = login("agent2@prod.local", "Password123!");
        mockMvc.perform(patch("/api/deliveries/" + d2 + "/status")
                        .header("Authorization", "Bearer " + agent2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "PICKED_UP"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/deliveries/" + d2 + "/fail")
                        .header("Authorization", "Bearer " + agent2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("failureReason", "Premises closed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        // Dispatcher agent list excludes inactiveAgent, orders lowest active workload first (agent2=0, agent1=1)
        mockMvc.perform(get("/api/deliveries/agents")
                        .header("Authorization", "Bearer " + dispToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].email").value("agent2@prod.local"))
                .andExpect(jsonPath("$[0].activeDeliveryCount").value(0))
                .andExpect(jsonPath("$[1].email").value("agent1@prod.local"))
                .andExpect(jsonPath("$[1].activeDeliveryCount").value(1));

        // Customer and agent are forbidden from listing all agents
        mockMvc.perform(get("/api/deliveries/agents")
                        .header("Authorization", "Bearer " + cust1Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/deliveries/agents")
                        .header("Authorization", "Bearer " + agent1Token))
                .andExpect(status().isForbidden());

        // Delivery summary + paged filter for dispatcher vs agent1
        mockMvc.perform(get("/api/deliveries/summary")
                        .header("Authorization", "Bearer " + dispToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDeliveries").value(2))
                .andExpect(jsonPath("$.assignedCount").value(1))
                .andExpect(jsonPath("$.failedCount").value(1));

        mockMvc.perform(get("/api/deliveries/summary")
                        .header("Authorization", "Bearer " + agent1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDeliveries").value(1))
                .andExpect(jsonPath("$.assignedCount").value(1));

        mockMvc.perform(get("/api/deliveries/paged")
                        .param("search", "Alpha")
                        .header("Authorization", "Bearer " + dispToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(d1.toString()))
                .andExpect(jsonPath("$.items[0].packageDescription").value("Cargo A"));
    }

    @Test
    void adminDashboardUsersPagedAuditActionFilterAndChainVerify() throws Exception {
        String adminToken = login("admin@prod.local", "Password123!");
        String cust1Token = login("cust1@prod.local", "Password123!");
        createOrder(cust1Token, "Audit Rec", "Audit Box", "3.0");

        mockMvc.perform(get("/api/admin/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(7))
                .andExpect(jsonPath("$.activeUsers").value(6))
                .andExpect(jsonPath("$.totalOrders").value(1));

        mockMvc.perform(get("/api/admin/users/paged")
                        .param("role", "DELIVERY_AGENT")
                        .param("active", "true")
                        .param("search", "Alpha")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].email").value("agent1@prod.local"));

        mockMvc.perform(get("/api/admin/audit-events")
                        .param("action", "ORDER_CREATED")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[0].action").value("ORDER_CREATED"));

        mockMvc.perform(get("/api/admin/audit-events/verify")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));

        // Non-admin cannot access admin summary or paged users
        mockMvc.perform(get("/api/admin/summary")
                        .header("Authorization", "Bearer " + cust1Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users/paged")
                        .header("Authorization", "Bearer " + cust1Token))
                .andExpect(status().isForbidden());
    }

    private User createUser(String email, String fullName, String rawPassword, Role role, boolean active) {
        User u = new User();
        u.setEmail(email);
        u.setFullName(fullName);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setRole(role);
        u.setActive(active);
        return userRepository.save(u);
    }

    private UUID createOrder(String token, String recipientName, String packageDescription, String weight) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "pickupAddress", "10 Warehouse Rd",
                                "deliveryAddress", "42 Market St",
                                "recipientName", recipientName,
                                "recipientPhone", "+91-9876543210",
                                "packageDescription", packageDescription,
                                "weightKg", new BigDecimal(weight),
                                "notes", "Test order"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createDelivery(String dispToken, UUID orderId) throws Exception {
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
