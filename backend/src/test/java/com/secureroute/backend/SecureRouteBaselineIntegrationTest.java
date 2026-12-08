package com.secureroute.backend;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.secureroute.backend.domain.Role;
import com.secureroute.backend.domain.User;
import com.secureroute.backend.repository.DeliveryRepository;
import com.secureroute.backend.repository.OrderRepository;
import com.secureroute.backend.repository.RevokedTokenRepository;
import com.secureroute.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecureRouteBaselineIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RevokedTokenRepository revokedTokenRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private DeliveryRepository deliveryRepository;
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

        admin = createUser("admin@test.local", "Admin User", "Password123!", Role.ADMIN);
        dispatcher = createUser("dispatcher@test.local", "Dispatcher User", "Password123!", Role.DISPATCHER);
        agent1 = createUser("agent1@test.local", "Agent One", "Password123!", Role.DELIVERY_AGENT);
        agent2 = createUser("agent2@test.local", "Agent Two", "Password123!", Role.DELIVERY_AGENT);
        customer = createUser("customer@test.local", "Customer One", "Password123!", Role.CUSTOMER);
    }

    @Test
    void fullLogisticsWorkflowEndToEnd() throws Exception {
        String customerToken = login("customer@test.local", "Password123!");
        String dispatcherToken = login("dispatcher@test.local", "Password123!");
        String agent1Token = login("agent1@test.local", "Password123!");

        // Customer creates order
        MvcResult createOrderResult = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "pickupAddress", "10 Warehouse Rd",
                                "deliveryAddress", "42 Market St",
                                "recipientName", "Priya Patel",
                                "recipientPhone", "+91-9876543210",
                                "packageDescription", "Medical supplies",
                                "weightKg", 2.5,
                                "notes", "Handle with care"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andReturn();

        UUID orderId = UUID.fromString(objectMapper.readTree(createOrderResult.getResponse().getContentAsString()).get("id").asText());

        // Dispatcher creates delivery
        MvcResult createDeliveryResult = mockMvc.perform(post("/api/deliveries")
                        .header("Authorization", "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("orderId", orderId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_ASSIGNMENT"))
                .andReturn();

        UUID deliveryId = UUID.fromString(objectMapper.readTree(createDeliveryResult.getResponse().getContentAsString()).get("id").asText());

        // Dispatcher assigns agent1, then reassigns to agent2 and back to agent1
        mockMvc.perform(post("/api/deliveries/" + deliveryId + "/assign")
                        .header("Authorization", "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("agentId", agent1.getId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"));

        mockMvc.perform(post("/api/deliveries/" + deliveryId + "/reassign")
                        .header("Authorization", "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("agentId", agent2.getId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedAgentId").value(agent2.getId().toString()));

        mockMvc.perform(post("/api/deliveries/" + deliveryId + "/reassign")
                        .header("Authorization", "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("agentId", agent1.getId()))))
                .andExpect(status().isOk());

        // Agent marks IN_TRANSIT and DELIVERED
        mockMvc.perform(patch("/api/deliveries/" + deliveryId + "/status")
                        .header("Authorization", "Bearer " + agent1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "IN_TRANSIT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_TRANSIT"));

        mockMvc.perform(post("/api/deliveries/" + deliveryId + "/complete")
                        .header("Authorization", "Bearer " + agent1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("proofOfDelivery", "Signed by Priya"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"));

        // Verify order status became DELIVERED
        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"));
    }

    @Test
    void adminCanCreateAndManageUsers() throws Exception {
        String adminToken = login("admin@test.local", "Password123!");

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)));

        MvcResult created = mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "newagent@test.local",
                                "fullName", "New Agent",
                                "password", "AgentPass1!",
                                "role", "DELIVERY_AGENT"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("DELIVERY_AGENT"))
                .andReturn();

        String newUserId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(patch("/api/admin/users/" + newUserId + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("role", "DISPATCHER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("DISPATCHER"));
    }

    @Test
    void registerAndCancelOrderWorks() throws Exception {
        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "fresh@test.local",
                                "fullName", "Fresh Customer",
                                "password", "FreshPass1!"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        String token = objectMapper.readTree(regResult.getResponse().getContentAsString()).get("token").asText();

        MvcResult orderResult = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "pickupAddress", "A",
                                "deliveryAddress", "B",
                                "recipientName", "Bob",
                                "recipientPhone", "9999999999",
                                "packageDescription", "Books",
                                "weightKg", 1.2
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        String orderId = objectMapper.readTree(orderResult.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Changed mind"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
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
