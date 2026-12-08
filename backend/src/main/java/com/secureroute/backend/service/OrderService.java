package com.secureroute.backend.service;

import com.secureroute.backend.domain.Delivery;
import com.secureroute.backend.domain.DeliveryStatus;
import com.secureroute.backend.domain.Order;
import com.secureroute.backend.domain.OrderStatus;
import com.secureroute.backend.domain.User;
import com.secureroute.backend.dto.OrderDtos.*;
import com.secureroute.backend.repository.DeliveryRepository;
import com.secureroute.backend.repository.OrderRepository;
import com.secureroute.backend.repository.UserRepository;
import com.secureroute.backend.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final DeliveryRepository deliveryRepository;

    public OrderService(
            OrderRepository orderRepository,
            UserRepository userRepository,
            DeliveryRepository deliveryRepository
    ) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.deliveryRepository = deliveryRepository;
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
        order.setNotes(request.notes());
        order = orderRepository.save(order);
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> listOrders() {
        return orderRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(OrderService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found: " + orderId));
        return toResponse(order);
    }

    @Transactional
    public OrderResponse updateOrder(UUID orderId, UpdateOrderRequest request) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found: " + orderId));
        if (order.getStatus() == OrderStatus.DELIVERED || order.getStatus() == OrderStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot modify order in status " + order.getStatus());
        }
        order.setPickupAddress(request.pickupAddress().trim());
        order.setDeliveryAddress(request.deliveryAddress().trim());
        order.setRecipientName(request.recipientName().trim());
        order.setRecipientPhone(request.recipientPhone().trim());
        order.setPackageDescription(request.packageDescription().trim());
        order.setWeightKg(request.weightKg());
        order.setNotes(request.notes());
        return toResponse(orderRepository.save(order));
    }

    @Transactional
    public OrderResponse cancelOrder(UUID orderId, CancelOrderRequest request) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found: " + orderId));
        if (order.getStatus() == OrderStatus.DELIVERED || order.getStatus() == OrderStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Order cannot be cancelled from " + order.getStatus());
        }
        order.setStatus(OrderStatus.CANCELLED);
        if (request != null && request.reason() != null && !request.reason().isBlank()) {
            order.setNotes(request.reason().trim());
        }
        deliveryRepository.findByOrderId(order.getId()).ifPresent(delivery -> {
            if (delivery.getStatus() != DeliveryStatus.DELIVERED) {
                delivery.setStatus(DeliveryStatus.CANCELLED);
                deliveryRepository.save(delivery);
            }
        });
        return toResponse(orderRepository.save(order));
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
