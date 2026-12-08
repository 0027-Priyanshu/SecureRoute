package com.secureroute.backend.service;

import com.secureroute.backend.audit.AuditService;
import com.secureroute.backend.domain.*;
import com.secureroute.backend.dto.OrderDtos.*;
import com.secureroute.backend.repository.DeliveryRepository;
import com.secureroute.backend.repository.OrderRepository;
import com.secureroute.backend.repository.UserRepository;
import com.secureroute.backend.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderService {

    private static final int MAX_PAGE_SIZE = 50;

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final DeliveryRepository deliveryRepository;
    private final AuditService auditService;

    public OrderService(
            OrderRepository orderRepository,
            UserRepository userRepository,
            DeliveryRepository deliveryRepository,
            AuditService auditService
    ) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.deliveryRepository = deliveryRepository;
        this.auditService = auditService;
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
        order.setNotes(request.notes() != null ? request.notes().trim() : null);
        order = orderRepository.save(order);

        auditService.recordAuthenticated(
                "ORDER",
                order.getId().toString(),
                "ORDER_CREATED",
                null,
                snapshot(order)
        );
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> listOrders(UserPrincipal principal, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), MAX_PAGE_SIZE));
        Page<Order> result = principal.getRole() == Role.CUSTOMER
                ? orderRepository.findByCustomerIdOrderByCreatedAtDesc(principal.getId(), pageable)
                : orderRepository.findAllByOrderByCreatedAtDesc(pageable);
        return result.getContent().stream()
                .map(OrderService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID orderId, UserPrincipal principal) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        enforceOrderReadOrWriteAccess(order, principal);
        return toResponse(order);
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
        order.setNotes(request.notes() != null ? request.notes().trim() : null);
        order = orderRepository.save(order);

        auditService.recordAuthenticated(
                "ORDER",
                order.getId().toString(),
                "ORDER_UPDATED",
                prev,
                snapshot(order)
        );
        return toResponse(order);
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

        deliveryRepository.findByOrderId(order.getId()).ifPresent(delivery -> {
            if (delivery.getStatus() != DeliveryStatus.DELIVERED && delivery.getStatus() != DeliveryStatus.CANCELLED) {
                Map<String, Object> prevDelivery = DeliveryService.snapshot(delivery);
                delivery.setStatus(DeliveryStatus.CANCELLED);
                deliveryRepository.save(delivery);
                auditService.recordAuthenticated(
                        "DELIVERY",
                        delivery.getId().toString(),
                        "DELIVERY_CANCELLED",
                        prevDelivery,
                        DeliveryService.snapshot(delivery)
                );
            }
        });

        return toResponse(order);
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
                order.getUpdatedAt()
        );
    }
}
