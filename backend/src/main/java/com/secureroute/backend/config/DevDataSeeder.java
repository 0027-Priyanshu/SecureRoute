package com.secureroute.backend.config;

import com.secureroute.backend.audit.AuditService;
import com.secureroute.backend.domain.*;
import com.secureroute.backend.repository.DeliveryRepository;
import com.secureroute.backend.repository.OrderRepository;
import com.secureroute.backend.repository.UserRepository;
import com.secureroute.backend.service.DeliveryService;
import com.secureroute.backend.service.OrderService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
@ConditionalOnProperty(name = "secureroute.seed.enabled", havingValue = "true")
public class DevDataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final DeliveryRepository deliveryRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final TransactionTemplate transactionTemplate;

    public DevDataSeeder(
            UserRepository userRepository,
            OrderRepository orderRepository,
            DeliveryRepository deliveryRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            TransactionTemplate transactionTemplate
    ) {
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.deliveryRepository = deliveryRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(String... args) {
        User admin = seedUser("admin@secureroute.local", "System Admin", "Admin123!", Role.ADMIN);
        User dispatcher = seedUser("dispatcher@secureroute.local", "Lead Dispatcher", "Dispatch123!", Role.DISPATCHER);
        User agent1 = seedUser("agent1@secureroute.local", "Ravi Kumar", "Agent123!", Role.DELIVERY_AGENT);
        User agent2 = seedUser("agent2@secureroute.local", "Meera Nair", "Agent123!", Role.DELIVERY_AGENT);
        User customer = seedUser("customer@secureroute.local", "Aarav Shah", "Customer123!", Role.CUSTOMER);

        if (orderRepository.count() == 0) {
            seedSampleOperations(admin, dispatcher, agent1, agent2, customer);
        }
    }

    private User seedUser(String email, String fullName, String rawPassword, Role role) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            User user = new User();
            user.setEmail(email);
            user.setFullName(fullName);
            user.setPasswordHash(passwordEncoder.encode(rawPassword));
            user.setRole(role);
            user.setActive(true);
            return userRepository.save(user);
        });
    }

    private void seedSampleOperations(User admin, User dispatcher, User agent1, User agent2, User customer) {
        transactionTemplate.executeWithoutResult(status -> {
            Instant now = Instant.now();

            // 1. Incoming unassigned order (Dispatcher Queue)
            Order unassigned = createOrder(
                    customer, "SR-DEMO-1001", "Central Hub, Sector 14",
                    "88 Residency Rd, Indiranagar", "Neha Verma", "+91-9820111201",
                    "Cold-chain medical kit", "3.40", OrderStatus.CREATED, "Keep upright"
            );
            auditService.recordActor(customer.getId(), Role.CUSTOMER.name(), "ORDER",
                    unassigned.getId().toString(), "ORDER_CREATED", null, OrderService.snapshot(unassigned));

            // 2. Delivery pending assignment
            Order pendingOrder = createOrder(
                    customer, "SR-DEMO-1002", "North Depot, Dock 4",
                    "19 Parkview Enclave", "Rohan Kulkarni", "+91-9820111202",
                    "Industrial sensor spare", "6.20", OrderStatus.CONFIRMED, "Gate code 4410"
            );
            Delivery pendingDelivery = createDelivery(pendingOrder, dispatcher, null,
                    DeliveryStatus.PENDING_ASSIGNMENT, null, null, null, null, null, null);
            auditService.recordActor(dispatcher.getId(), Role.DISPATCHER.name(), "DELIVERY",
                    pendingDelivery.getId().toString(), "DELIVERY_CREATED", null, DeliveryService.snapshot(pendingDelivery));

            // 3. Assigned delivery awaiting pickup (Agent 1)
            Order assignedOrder = createOrder(
                    customer, "SR-DEMO-1003", "Metro Fulfillment Center",
                    "402 Skyline Towers", "Ananya Bose", "+91-9820111203",
                    "Signed legal documents", "0.80", OrderStatus.IN_DELIVERY, "ID verification required"
            );
            Delivery assignedDelivery = createDelivery(assignedOrder, dispatcher, agent1,
                    DeliveryStatus.ASSIGNED, now.minus(45, ChronoUnit.MINUTES), null, null, null, null, null);
            auditService.recordActor(dispatcher.getId(), Role.DISPATCHER.name(), "DELIVERY",
                    assignedDelivery.getId().toString(), "DELIVERY_ASSIGNED", null, DeliveryService.snapshot(assignedDelivery));

            // 4. In-transit delivery (Agent 2)
            Order transitOrder = createOrder(
                    customer, "SR-DEMO-1004", "Central Hub, Bay 2",
                    "77 Lakefront Ave", "Kabir Mehta", "+91-9820111204",
                    "Precision optical lens", "1.90", OrderStatus.IN_DELIVERY, "Fragile"
            );
            Delivery transitDelivery = createDelivery(transitOrder, dispatcher, agent2,
                    DeliveryStatus.IN_TRANSIT, now.minus(2, ChronoUnit.HOURS),
                    now.minus(90, ChronoUnit.MINUTES), now.minus(40, ChronoUnit.MINUTES), null, null, null);
            auditService.recordActor(agent2.getId(), Role.DELIVERY_AGENT.name(), "DELIVERY",
                    transitDelivery.getId().toString(), "DELIVERY_STATUS_CHANGED", null, DeliveryService.snapshot(transitDelivery));

            // 5. Completed delivery (Agent 1)
            Order deliveredOrder = createOrder(
                    customer, "SR-DEMO-1005", "East Warehouse",
                    "12 Cedar Lane", "Siddharth Iyer", "+91-9820111205",
                    "Server rack hardware", "12.50", OrderStatus.DELIVERED, null
            );
            Delivery deliveredDelivery = createDelivery(deliveredOrder, dispatcher, agent1,
                    DeliveryStatus.DELIVERED, now.minus(6, ChronoUnit.HOURS),
                    now.minus(5, ChronoUnit.HOURS), now.minus(4, ChronoUnit.HOURS),
                    now.minus(3, ChronoUnit.HOURS), "Signed by S. Iyer (OTP #8492)", null);
            auditService.recordActor(agent1.getId(), Role.DELIVERY_AGENT.name(), "DELIVERY",
                    deliveredDelivery.getId().toString(), "DELIVERY_COMPLETED", null, DeliveryService.snapshot(deliveredDelivery));

            // 6. Failed delivery (Agent 2)
            Order failedOrder = createOrder(
                    customer, "SR-DEMO-1006", "South Cross Dock",
                    "55 Harbor Plaza, Suite 9", "Divya Menon", "+91-9820111206",
                    "Retail POS terminal", "4.10", OrderStatus.IN_DELIVERY, "Business hours only"
            );
            Delivery failedDelivery = createDelivery(failedOrder, dispatcher, agent2,
                    DeliveryStatus.FAILED, now.minus(8, ChronoUnit.HOURS),
                    now.minus(7, ChronoUnit.HOURS), now.minus(6, ChronoUnit.HOURS),
                    now.minus(5, ChronoUnit.HOURS), null, "Recipient office closed after 18:00; 2 contact attempts");
            auditService.recordActor(agent2.getId(), Role.DELIVERY_AGENT.name(), "DELIVERY",
                    failedDelivery.getId().toString(), "DELIVERY_FAILED", null, DeliveryService.snapshot(failedDelivery));

            // 7. System audit baseline check event
            auditService.recordActor(admin.getId(), Role.ADMIN.name(), "SYSTEM",
                    "dev-seed", "DEV_SEED_INITIALIZED", null,
                    java.util.Map.of("seededOrders", 6));
        });
    }

    private Order createOrder(
            User customer,
            String trackingCode,
            String pickup,
            String deliveryAddr,
            String recipientName,
            String recipientPhone,
            String description,
            String weightKg,
            OrderStatus status,
            String notes
    ) {
        Order o = new Order();
        o.setTrackingCode(trackingCode);
        o.setCustomer(customer);
        o.setPickupAddress(pickup);
        o.setDeliveryAddress(deliveryAddr);
        o.setRecipientName(recipientName);
        o.setRecipientPhone(recipientPhone);
        o.setPackageDescription(description);
        o.setWeightKg(new BigDecimal(weightKg));
        o.setStatus(status);
        o.setNotes(notes);
        return orderRepository.save(o);
    }

    private Delivery createDelivery(
            Order order,
            User dispatcher,
            User agent,
            DeliveryStatus status,
            Instant assignedAt,
            Instant pickedUpAt,
            Instant inTransitAt,
            Instant completedAt,
            String proof,
            String failureReason
    ) {
        Delivery d = new Delivery();
        d.setOrder(order);
        d.setDispatcher(dispatcher);
        d.setAssignedAgent(agent);
        d.setStatus(status);
        d.setAssignedAt(assignedAt);
        d.setPickedUpAt(pickedUpAt);
        d.setInTransitAt(inTransitAt);
        d.setCompletedAt(completedAt);
        d.setProofOfDelivery(proof);
        d.setFailureReason(failureReason);
        return deliveryRepository.save(d);
    }
}
