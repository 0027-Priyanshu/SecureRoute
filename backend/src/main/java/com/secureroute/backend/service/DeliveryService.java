package com.secureroute.backend.service;

import com.secureroute.backend.audit.AuditService;
import com.secureroute.backend.domain.*;
import com.secureroute.backend.dto.DeliveryDtos.*;
import com.secureroute.backend.dto.PageResult;
import com.secureroute.backend.repository.DeliveryRepository;
import com.secureroute.backend.repository.OrderRepository;
import com.secureroute.backend.repository.UserRepository;
import com.secureroute.backend.security.UserPrincipal;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;

@Service
public class DeliveryService {

    private static final int MAX_PAGE_SIZE = 50;

    private static final Map<DeliveryStatus, Set<DeliveryStatus>> ALLOWED_TRANSITIONS = Map.of(
            DeliveryStatus.PENDING_ASSIGNMENT, Set.of(DeliveryStatus.ASSIGNED, DeliveryStatus.CANCELLED),
            DeliveryStatus.ASSIGNED, Set.of(DeliveryStatus.PICKED_UP, DeliveryStatus.IN_TRANSIT, DeliveryStatus.CANCELLED),
            DeliveryStatus.PICKED_UP, Set.of(DeliveryStatus.IN_TRANSIT, DeliveryStatus.DELIVERED, DeliveryStatus.FAILED, DeliveryStatus.CANCELLED),
            DeliveryStatus.IN_TRANSIT, Set.of(DeliveryStatus.DELIVERED, DeliveryStatus.FAILED, DeliveryStatus.CANCELLED),
            DeliveryStatus.DELIVERED, Set.of(),
            DeliveryStatus.FAILED, Set.of(),
            DeliveryStatus.CANCELLED, Set.of()
    );

    private final DeliveryRepository deliveryRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final NamedParameterJdbcTemplate jdbc;

    public DeliveryService(
            DeliveryRepository deliveryRepository,
            OrderRepository orderRepository,
            UserRepository userRepository,
            AuditService auditService,
            NamedParameterJdbcTemplate jdbc
    ) {
        this.deliveryRepository = deliveryRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.jdbc = jdbc;
    }

    @Transactional
    public DeliveryResponse createDelivery(CreateDeliveryRequest request, UserPrincipal dispatcherPrincipal) {
        Order order = orderRepository.findById(request.orderId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order.getStatus() == OrderStatus.CANCELLED || order.getStatus() == OrderStatus.DELIVERED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot create delivery for order in status " + order.getStatus());
        }
        if (deliveryRepository.findByOrderId(order.getId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Delivery already exists for order");
        }
        User dispatcher = userRepository.findById(dispatcherPrincipal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dispatcher not found"));

        Map<String, Object> prevOrder = OrderService.snapshot(order);
        order.setStatus(OrderStatus.CONFIRMED);
        orderRepository.save(order);
        auditService.recordAuthenticated(
                "ORDER",
                order.getId().toString(),
                "ORDER_CONFIRMED",
                prevOrder,
                OrderService.snapshot(order)
        );

        Delivery delivery = new Delivery();
        delivery.setOrder(order);
        delivery.setDispatcher(dispatcher);
        delivery.setStatus(DeliveryStatus.PENDING_ASSIGNMENT);
        delivery = deliveryRepository.save(delivery);

        auditService.recordAuthenticated(
                "DELIVERY",
                delivery.getId().toString(),
                "DELIVERY_CREATED",
                null,
                snapshot(delivery)
        );
        return toResponse(delivery);
    }

    @Transactional(readOnly = true)
    public List<DeliveryResponse> listDeliveries(UserPrincipal principal, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), MAX_PAGE_SIZE));
        Page<Delivery> result = principal.getRole() == Role.DELIVERY_AGENT
                ? deliveryRepository.findByAssignedAgentIdOrderByCreatedAtDesc(principal.getId(), pageable)
                : deliveryRepository.findAllByOrderByCreatedAtDesc(pageable);
        return result.getContent().stream()
                .map(DeliveryService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResult<DeliveryResponse> listDeliveriesPaged(
            UserPrincipal principal,
            DeliveryStatus status,
            String search,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<Delivery> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (principal.getRole() == Role.DELIVERY_AGENT) {
                predicates.add(cb.equal(root.get("assignedAgent").get("id"), principal.getId()));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                Join<Delivery, Order> orderJoin = root.join("order", JoinType.INNER);
                Join<Delivery, User> agentJoin = root.join("assignedAgent", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.like(cb.lower(orderJoin.get("trackingCode")), pattern),
                        cb.like(cb.lower(orderJoin.get("recipientName")), pattern),
                        cb.like(cb.lower(orderJoin.get("deliveryAddress")), pattern),
                        cb.like(cb.lower(agentJoin.get("fullName")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<Delivery> result = deliveryRepository.findAll(spec, pageable);
        List<DeliveryResponse> items = result.getContent().stream()
                .map(DeliveryService::toResponse)
                .toList();
        return new PageResult<>(items, safePage, safeSize, result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public DeliveryDashboardSummary getDashboardSummary(UserPrincipal principal) {
        boolean isAgent = principal.getRole() == Role.DELIVERY_AGENT;
        String whereClause = isAgent ? " WHERE assigned_agent_id = :agentId" : "";
        MapSqlParameterSource params = new MapSqlParameterSource();
        if (isAgent) {
            params.addValue("agentId", principal.getId());
        }

        return jdbc.queryForObject(
                """
                SELECT
                    COUNT(*) AS total_deliveries,
                    COUNT(*) FILTER (WHERE status = 'PENDING_ASSIGNMENT') AS pending_assignment_count,
                    COUNT(*) FILTER (WHERE status = 'ASSIGNED') AS assigned_count,
                    COUNT(*) FILTER (WHERE status = 'PICKED_UP') AS picked_up_count,
                    COUNT(*) FILTER (WHERE status = 'IN_TRANSIT') AS in_transit_count,
                    COUNT(*) FILTER (WHERE status = 'DELIVERED') AS delivered_count,
                    COUNT(*) FILTER (WHERE status = 'FAILED') AS failed_count,
                    COUNT(*) FILTER (WHERE status = 'CANCELLED') AS cancelled_count
                FROM deliveries
                """ + whereClause,
                params,
                (rs, rowNum) -> new DeliveryDashboardSummary(
                        rs.getLong("total_deliveries"),
                        rs.getLong("pending_assignment_count"),
                        rs.getLong("assigned_count"),
                        rs.getLong("picked_up_count"),
                        rs.getLong("in_transit_count"),
                        rs.getLong("delivered_count"),
                        rs.getLong("failed_count"),
                        rs.getLong("cancelled_count")
                )
        );
    }

    @Transactional(readOnly = true)
    public List<AgentOptionResponse> listAvailableAgents() {
        return userRepository.findActiveAgentsWithWorkload().stream()
                .map(row -> new AgentOptionResponse(
                        (UUID) row[0],
                        (String) row[1],
                        (String) row[2],
                        ((Number) row[3]).longValue()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getDelivery(UUID deliveryId, UserPrincipal principal) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found"));
        enforceDeliveryReadAccess(delivery, principal);
        return toResponse(delivery);
    }

    @Transactional
    public DeliveryResponse assignDelivery(UUID deliveryId, AssignDeliveryRequest request, UserPrincipal dispatcherPrincipal) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found"));
        if (delivery.getStatus() != DeliveryStatus.PENDING_ASSIGNMENT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Delivery is already in status " + delivery.getStatus());
        }
        User agent = requireActiveAgent(request.agentId());
        User dispatcher = userRepository.findById(dispatcherPrincipal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dispatcher not found"));

        Map<String, Object> prevDelivery = snapshot(delivery);
        Map<String, Object> prevOrder = OrderService.snapshot(delivery.getOrder());

        delivery.setAssignedAgent(agent);
        delivery.setDispatcher(dispatcher);
        delivery.setStatus(DeliveryStatus.ASSIGNED);
        delivery.setAssignedAt(Instant.now());
        delivery.getOrder().setStatus(OrderStatus.IN_DELIVERY);
        orderRepository.save(delivery.getOrder());
        delivery = deliveryRepository.save(delivery);

        auditService.recordAuthenticated(
                "DELIVERY",
                delivery.getId().toString(),
                "DELIVERY_ASSIGNED",
                prevDelivery,
                snapshot(delivery)
        );
        auditService.recordAuthenticated(
                "ORDER",
                delivery.getOrder().getId().toString(),
                "ORDER_IN_DELIVERY",
                prevOrder,
                OrderService.snapshot(delivery.getOrder())
        );
        return toResponse(delivery);
    }

    @Transactional
    public DeliveryResponse reassignDelivery(UUID deliveryId, AssignDeliveryRequest request, UserPrincipal dispatcherPrincipal) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found"));
        if (delivery.getStatus() == DeliveryStatus.DELIVERED
                || delivery.getStatus() == DeliveryStatus.FAILED
                || delivery.getStatus() == DeliveryStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot reassign delivery in status " + delivery.getStatus());
        }
        User newAgent = requireActiveAgent(request.agentId());
        User dispatcher = userRepository.findById(dispatcherPrincipal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dispatcher not found"));

        Map<String, Object> prevDelivery = snapshot(delivery);
        delivery.setAssignedAgent(newAgent);
        delivery.setDispatcher(dispatcher);
        delivery.setStatus(DeliveryStatus.ASSIGNED);
        delivery.setAssignedAt(Instant.now());
        delivery = deliveryRepository.save(delivery);

        auditService.recordAuthenticated(
                "DELIVERY",
                delivery.getId().toString(),
                "DELIVERY_REASSIGNED",
                prevDelivery,
                snapshot(delivery)
        );
        return toResponse(delivery);
    }

    @Transactional
    public DeliveryResponse updateStatus(UUID deliveryId, UpdateDeliveryStatusRequest request, UserPrincipal principal) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found"));
        enforceDeliveryAgentOrAdminAccess(delivery, principal);

        DeliveryStatus target = request.status();
        validateTransition(delivery.getStatus(), target);
        if (target != DeliveryStatus.PICKED_UP && target != DeliveryStatus.IN_TRANSIT) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Status endpoint supports only PICKED_UP or IN_TRANSIT; use /complete, /fail, or order /cancel"
            );
        }

        Map<String, Object> prevDelivery = snapshot(delivery);
        delivery.setStatus(target);
        Instant now = Instant.now();
        if (target == DeliveryStatus.PICKED_UP && delivery.getPickedUpAt() == null) {
            delivery.setPickedUpAt(now);
        } else if (target == DeliveryStatus.IN_TRANSIT && delivery.getInTransitAt() == null) {
            delivery.setInTransitAt(now);
        }
        delivery.getOrder().setStatus(OrderStatus.IN_DELIVERY);
        orderRepository.save(delivery.getOrder());
        delivery = deliveryRepository.save(delivery);

        auditService.recordAuthenticated(
                "DELIVERY",
                delivery.getId().toString(),
                "DELIVERY_STATUS_CHANGED",
                prevDelivery,
                snapshot(delivery)
        );
        return toResponse(delivery);
    }

    @Transactional
    public DeliveryResponse completeDelivery(UUID deliveryId, CompleteDeliveryRequest request, UserPrincipal principal) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found"));
        enforceDeliveryAgentOrAdminAccess(delivery, principal);
        validateTransition(delivery.getStatus(), DeliveryStatus.DELIVERED);

        Map<String, Object> prevDelivery = snapshot(delivery);
        Map<String, Object> prevOrder = OrderService.snapshot(delivery.getOrder());

        delivery.setStatus(DeliveryStatus.DELIVERED);
        delivery.setProofOfDelivery(request.proofOfDelivery().trim());
        delivery.setCompletedAt(Instant.now());
        delivery.getOrder().setStatus(OrderStatus.DELIVERED);
        orderRepository.save(delivery.getOrder());
        delivery = deliveryRepository.save(delivery);

        auditService.recordAuthenticated(
                "DELIVERY",
                delivery.getId().toString(),
                "DELIVERY_COMPLETED",
                prevDelivery,
                snapshot(delivery)
        );
        auditService.recordAuthenticated(
                "ORDER",
                delivery.getOrder().getId().toString(),
                "ORDER_DELIVERED",
                prevOrder,
                OrderService.snapshot(delivery.getOrder())
        );
        return toResponse(delivery);
    }

    @Transactional
    public DeliveryResponse failDelivery(UUID deliveryId, FailDeliveryRequest request, UserPrincipal principal) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found"));
        enforceDeliveryAgentOrAdminAccess(delivery, principal);
        validateTransition(delivery.getStatus(), DeliveryStatus.FAILED);

        Map<String, Object> prevDelivery = snapshot(delivery);
        delivery.setStatus(DeliveryStatus.FAILED);
        delivery.setFailureReason(request.failureReason().trim());
        delivery.setCompletedAt(Instant.now());
        delivery = deliveryRepository.save(delivery);

        auditService.recordAuthenticated(
                "DELIVERY",
                delivery.getId().toString(),
                "DELIVERY_FAILED",
                prevDelivery,
                snapshot(delivery)
        );
        return toResponse(delivery);
    }

    private User requireActiveAgent(UUID agentId) {
        User agent = userRepository.findById(agentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Agent not found"));
        if (agent.getRole() != Role.DELIVERY_AGENT || !agent.isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Target user is not an active delivery agent");
        }
        return agent;
    }

    private void validateTransition(DeliveryStatus current, DeliveryStatus target) {
        Set<DeliveryStatus> allowed = ALLOWED_TRANSITIONS.getOrDefault(current, Set.of());
        if (!allowed.contains(target)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Invalid delivery transition from " + current + " to " + target
            );
        }
    }

    private void enforceDeliveryReadAccess(Delivery delivery, UserPrincipal principal) {
        if (principal.getRole() == Role.ADMIN || principal.getRole() == Role.DISPATCHER) {
            return;
        }
        if (principal.getRole() == Role.CUSTOMER
                && delivery.getOrder().getCustomer().getId().equals(principal.getId())) {
            return;
        }
        if (principal.getRole() == Role.DELIVERY_AGENT
                && delivery.getAssignedAgent() != null
                && delivery.getAssignedAgent().getId().equals(principal.getId())) {
            return;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized to access this delivery");
    }

    private void enforceDeliveryAgentOrAdminAccess(Delivery delivery, UserPrincipal principal) {
        if (principal.getRole() == Role.ADMIN) {
            return;
        }
        if (principal.getRole() == Role.DELIVERY_AGENT
                && delivery.getAssignedAgent() != null
                && delivery.getAssignedAgent().getId().equals(principal.getId())) {
            return;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized to modify this delivery");
    }

    public static Map<String, Object> snapshot(Delivery delivery) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", delivery.getId().toString());
        map.put("orderId", delivery.getOrder().getId().toString());
        map.put("assignedAgentId", delivery.getAssignedAgent() != null ? delivery.getAssignedAgent().getId().toString() : null);
        map.put("dispatcherId", delivery.getDispatcher() != null ? delivery.getDispatcher().getId().toString() : null);
        map.put("status", delivery.getStatus().name());
        map.put("failureReason", delivery.getFailureReason());
        map.put("proofOfDelivery", delivery.getProofOfDelivery());
        return map;
    }

    public static DeliveryResponse toResponse(Delivery delivery) {
        Order order = delivery.getOrder();
        return new DeliveryResponse(
                delivery.getId(),
                order.getId(),
                order.getTrackingCode(),
                order.getPickupAddress(),
                order.getDeliveryAddress(),
                order.getRecipientName(),
                order.getRecipientPhone(),
                delivery.getAssignedAgent() != null ? delivery.getAssignedAgent().getId() : null,
                delivery.getAssignedAgent() != null ? delivery.getAssignedAgent().getFullName() : null,
                delivery.getDispatcher() != null ? delivery.getDispatcher().getId() : null,
                delivery.getStatus(),
                delivery.getFailureReason(),
                delivery.getProofOfDelivery(),
                delivery.getAssignedAt(),
                delivery.getPickedUpAt(),
                delivery.getInTransitAt(),
                delivery.getCompletedAt(),
                delivery.getCreatedAt(),
                delivery.getUpdatedAt(),
                order.getPackageDescription(),
                order.getWeightKg(),
                order.getNotes(),
                order.getCustomer().getEmail()
        );
    }
}
