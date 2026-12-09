package com.secureroute.backend.service;

import com.secureroute.backend.audit.AuditService;
import com.secureroute.backend.domain.*;
import com.secureroute.backend.dto.OrderDtos.*;
import com.secureroute.backend.dto.PageResult;
import com.secureroute.backend.repository.DeliveryRepository;
import com.secureroute.backend.repository.OrderRepository;
import com.secureroute.backend.repository.UserRepository;
import com.secureroute.backend.security.UserPrincipal;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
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

import java.util.*;

@Service
public class OrderService {

    private static final int MAX_PAGE_SIZE = 50;

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final DeliveryRepository deliveryRepository;
    private final AuditService auditService;
    private final NamedParameterJdbcTemplate jdbc;

    public OrderService(
            OrderRepository orderRepository,
            UserRepository userRepository,
            DeliveryRepository deliveryRepository,
            AuditService auditService,
            NamedParameterJdbcTemplate jdbc
    ) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.deliveryRepository = deliveryRepository;
        this.auditService = auditService;
        this.jdbc = jdbc;
    }

    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request, UserPrincipal principal) {
        User customer = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));
        Order order = new Order();
        order.setTrackingCode("SR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        order.setCustomer(customer);
        order.setPickupAddress(request.pickupAddress().trim());
        order.setDeliveryAddress(request.deliveryAddress().trim());
        order.setRecipientName(request.recipientName().trim());
        order.setRecipientPhone(request.recipientPhone().trim());
        order.setPackageDescription(request.packageDescription().trim());
        order.setWeightKg(request.weightKg());
        order.setStatus(OrderStatus.CREATED);
        order.setNotes(request.notes() != null && !request.notes().isBlank() ? request.notes().trim() : null);
        order = orderRepository.save(order);

        auditService.recordAuthenticated(
                "ORDER",
                order.getId().toString(),
                "ORDER_CREATED",
                null,
                snapshot(order)
        );
        return toResponse(order, null);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> listOrders(UserPrincipal principal, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), MAX_PAGE_SIZE));
        Page<Order> result = principal.getRole() == Role.CUSTOMER
                ? orderRepository.findByCustomerIdOrderByCreatedAtDesc(principal.getId(), pageable)
                : orderRepository.findAllByOrderByCreatedAtDesc(pageable);
        return mapWithDeliveries(result.getContent());
    }

    @Transactional(readOnly = true)
    public PageResult<OrderResponse> listOrdersPaged(
            UserPrincipal principal,
            OrderStatus status,
            String search,
            boolean unassignedOnly,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<Order> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (principal.getRole() == Role.CUSTOMER) {
                predicates.add(cb.equal(root.get("customer").get("id"), principal.getId()));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (unassignedOnly) {
                predicates.add(cb.equal(root.get("status"), OrderStatus.CREATED));
                Subquery<UUID> deliverySub = query.subquery(UUID.class);
                Root<Delivery> deliveryRoot = deliverySub.from(Delivery.class);
                deliverySub.select(deliveryRoot.get("id"))
                        .where(cb.equal(deliveryRoot.get("order"), root));
                predicates.add(cb.not(cb.exists(deliverySub)));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("trackingCode")), pattern),
                        cb.like(cb.lower(root.get("recipientName")), pattern),
                        cb.like(cb.lower(root.get("deliveryAddress")), pattern),
                        cb.like(cb.lower(root.get("packageDescription")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<Order> result = orderRepository.findAll(spec, pageable);
        List<OrderResponse> items = mapWithDeliveries(result.getContent());
        return new PageResult<>(items, safePage, safeSize, result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public OrderDashboardSummary getDashboardSummary(UserPrincipal principal) {
        boolean isCustomer = principal.getRole() == Role.CUSTOMER;
        String whereClause = isCustomer ? " WHERE o.customer_id = :customerId" : "";
        MapSqlParameterSource params = new MapSqlParameterSource();
        if (isCustomer) {
            params.addValue("customerId", principal.getId());
        }

        return jdbc.queryForObject(
                """
                SELECT
                    COUNT(*) AS total_orders,
                    COUNT(*) FILTER (WHERE o.status = 'CREATED') AS created_count,
                    COUNT(*) FILTER (WHERE o.status = 'CONFIRMED') AS confirmed_count,
                    COUNT(*) FILTER (WHERE o.status = 'IN_DELIVERY') AS in_delivery_count,
                    COUNT(*) FILTER (WHERE o.status = 'DELIVERED') AS delivered_count,
                    COUNT(*) FILTER (WHERE o.status = 'CANCELLED') AS cancelled_count,
                    COUNT(*) FILTER (WHERE o.status IN ('CREATED', 'CONFIRMED', 'IN_DELIVERY')
                        AND (d.status IS NULL OR d.status NOT IN ('FAILED', 'CANCELLED', 'DELIVERED'))) AS active_delivery_count,
                    COUNT(*) FILTER (WHERE o.status = 'CREATED' AND d.id IS NULL) AS unassigned_count,
                    COUNT(*) FILTER (WHERE d.status = 'PENDING_ASSIGNMENT') AS pending_assignment_count,
                    COUNT(*) FILTER (WHERE d.status = 'ASSIGNED') AS assigned_count,
                    COUNT(*) FILTER (WHERE d.status = 'PICKED_UP') AS picked_up_count,
                    COUNT(*) FILTER (WHERE d.status = 'IN_TRANSIT') AS in_transit_count,
                    COUNT(*) FILTER (WHERE d.status = 'FAILED') AS failed_delivery_count
                FROM orders o
                LEFT JOIN deliveries d ON d.order_id = o.id
                """ + whereClause,
                params,
                (rs, rowNum) -> new OrderDashboardSummary(
                        rs.getLong("total_orders"),
                        rs.getLong("created_count"),
                        rs.getLong("confirmed_count"),
                        rs.getLong("in_delivery_count"),
                        rs.getLong("delivered_count"),
                        rs.getLong("cancelled_count"),
                        rs.getLong("active_delivery_count"),
                        rs.getLong("unassigned_count"),
                        rs.getLong("pending_assignment_count"),
                        rs.getLong("assigned_count"),
                        rs.getLong("picked_up_count"),
                        rs.getLong("in_transit_count"),
                        rs.getLong("failed_delivery_count")
                )
        );
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID orderId, UserPrincipal principal) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        enforceOrderReadOrWriteAccess(order, principal);
        Delivery delivery = deliveryRepository.findByOrderId(order.getId()).orElse(null);
        return toResponse(order, delivery);
    }

    @Transactional
    public OrderResponse updateOrder(UUID orderId, UpdateOrderRequest request, UserPrincipal principal) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        enforceOrderReadOrWriteAccess(order, principal);
        if (order.getStatus() != OrderStatus.CREATED && order.getStatus() != OrderStatus.CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot modify order in status " + order.getStatus());
        }

        Map<String, Object> prev = snapshot(order);
        order.setPickupAddress(request.pickupAddress().trim());
        order.setDeliveryAddress(request.deliveryAddress().trim());
        order.setRecipientName(request.recipientName().trim());
        order.setRecipientPhone(request.recipientPhone().trim());
        order.setPackageDescription(request.packageDescription().trim());
        order.setWeightKg(request.weightKg());
        order.setNotes(request.notes() != null && !request.notes().isBlank() ? request.notes().trim() : null);
        order = orderRepository.save(order);

        auditService.recordAuthenticated(
                "ORDER",
                order.getId().toString(),
                "ORDER_UPDATED",
                prev,
                snapshot(order)
        );
        Delivery delivery = deliveryRepository.findByOrderId(order.getId()).orElse(null);
        return toResponse(order, delivery);
    }

    @Transactional
    public OrderResponse cancelOrder(UUID orderId, CancelOrderRequest request, UserPrincipal principal) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        enforceOrderReadOrWriteAccess(order, principal);
        if (order.getStatus() == OrderStatus.DELIVERED || order.getStatus() == OrderStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order cannot be cancelled from " + order.getStatus());
        }

        Map<String, Object> prevOrder = snapshot(order);
        order.setStatus(OrderStatus.CANCELLED);
        if (request != null && request.reason() != null && !request.reason().isBlank()) {
            order.setNotes(request.reason().trim());
        }
        order = orderRepository.save(order);

        auditService.recordAuthenticated(
                "ORDER",
                order.getId().toString(),
                "ORDER_CANCELLED",
                prevOrder,
                snapshot(order)
        );

        Delivery linkedDelivery = deliveryRepository.findByOrderId(order.getId()).orElse(null);
        if (linkedDelivery != null
                && linkedDelivery.getStatus() != DeliveryStatus.DELIVERED
                && linkedDelivery.getStatus() != DeliveryStatus.CANCELLED) {
            Map<String, Object> prevDelivery = DeliveryService.snapshot(linkedDelivery);
            linkedDelivery.setStatus(DeliveryStatus.CANCELLED);
            linkedDelivery = deliveryRepository.save(linkedDelivery);
            auditService.recordAuthenticated(
                    "DELIVERY",
                    linkedDelivery.getId().toString(),
                    "DELIVERY_CANCELLED",
                    prevDelivery,
                    DeliveryService.snapshot(linkedDelivery)
            );
        }

        return toResponse(order, linkedDelivery);
    }

    private List<OrderResponse> mapWithDeliveries(List<Order> orders) {
        if (orders.isEmpty()) {
            return List.of();
        }
        List<UUID> orderIds = orders.stream().map(Order::getId).toList();
        Map<UUID, Delivery> deliveriesByOrderId = new HashMap<>(orderIds.size());
        for (Delivery d : deliveryRepository.findByOrderIdInWithAgent(orderIds)) {
            deliveriesByOrderId.put(d.getOrder().getId(), d);
        }
        return orders.stream()
                .map(o -> toResponse(o, deliveriesByOrderId.get(o.getId())))
                .toList();
    }

    private void enforceOrderReadOrWriteAccess(Order order, UserPrincipal principal) {
        if (principal.getRole() == Role.ADMIN || principal.getRole() == Role.DISPATCHER) {
            return;
        }
        if (principal.getRole() == Role.CUSTOMER && order.getCustomer().getId().equals(principal.getId())) {
            return;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized to access this order");
    }

    public static Map<String, Object> snapshot(Order order) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", order.getId().toString());
        map.put("trackingCode", order.getTrackingCode());
        map.put("customerId", order.getCustomer().getId().toString());
        map.put("pickupAddress", order.getPickupAddress());
        map.put("deliveryAddress", order.getDeliveryAddress());
        map.put("recipientName", order.getRecipientName());
        map.put("recipientPhone", order.getRecipientPhone());
        map.put("packageDescription", order.getPackageDescription());
        map.put("status", order.getStatus().name());
        map.put("weightKg", order.getWeightKg());
        map.put("notes", order.getNotes());
        return map;
    }

    public static OrderResponse toResponse(Order order) {
        return toResponse(order, null);
    }

    public static OrderResponse toResponse(Order order, Delivery delivery) {
        DeliverySummary summary = delivery == null ? null : new DeliverySummary(
                delivery.getId(),
                delivery.getStatus(),
                delivery.getAssignedAgent() != null ? delivery.getAssignedAgent().getId() : null,
                delivery.getAssignedAgent() != null ? delivery.getAssignedAgent().getFullName() : null,
                delivery.getFailureReason(),
                delivery.getProofOfDelivery(),
                delivery.getAssignedAt(),
                delivery.getPickedUpAt(),
                delivery.getInTransitAt(),
                delivery.getCompletedAt(),
                delivery.getCreatedAt(),
                delivery.getUpdatedAt()
        );
        return new OrderResponse(
                order.getId(),
                order.getTrackingCode(),
                order.getCustomer().getId(),
                order.getCustomer().getEmail(),
                order.getPickupAddress(),
                order.getDeliveryAddress(),
                order.getRecipientName(),
                order.getRecipientPhone(),
                order.getPackageDescription(),
                order.getWeightKg(),
                order.getStatus(),
                order.getNotes(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                summary
        );
    }
}
