package com.secureroute.backend.service;

import com.secureroute.backend.domain.*;
import com.secureroute.backend.dto.DeliveryDtos.*;
import com.secureroute.backend.repository.DeliveryRepository;
import com.secureroute.backend.repository.OrderRepository;
import com.secureroute.backend.repository.UserRepository;
import com.secureroute.backend.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class DeliveryService {

    private final DeliveryRepository deliveryRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;

    public DeliveryService(
            DeliveryRepository deliveryRepository,
            OrderRepository orderRepository,
            UserRepository userRepository
    ) {
        this.deliveryRepository = deliveryRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public DeliveryResponse createDelivery(CreateDeliveryRequest request, UserPrincipal dispatcherPrincipal) {
        Order order = orderRepository.findById(request.orderId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (order.getStatus() == OrderStatus.CANCELLED || order.getStatus() == OrderStatus.DELIVERED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot create delivery for order in status " + order.getStatus());
        }
        if (deliveryRepository.findByOrderId(order.getId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Delivery already exists for order");
        }
        User dispatcher = userRepository.findById(dispatcherPrincipal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dispatcher not found"));

        order.setStatus(OrderStatus.CONFIRMED);
        orderRepository.save(order);

        Delivery delivery = new Delivery();
        delivery.setOrder(order);
        delivery.setDispatcher(dispatcher);
        delivery.setStatus(DeliveryStatus.PENDING_ASSIGNMENT);
        return toResponse(deliveryRepository.save(delivery));
    }

    @Transactional(readOnly = true)
    public List<DeliveryResponse> listDeliveries() {
        return deliveryRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(DeliveryService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getDelivery(UUID deliveryId) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found: " + deliveryId));
        return toResponse(delivery);
    }

    @Transactional
    public DeliveryResponse assignDelivery(UUID deliveryId, AssignDeliveryRequest request, UserPrincipal dispatcherPrincipal) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found"));
        User agent = userRepository.findById(request.agentId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Agent not found"));
        if (agent.getRole() != Role.DELIVERY_AGENT || !agent.isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Target user is not an active delivery agent");
        }
        User dispatcher = userRepository.findById(dispatcherPrincipal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dispatcher not found"));

        delivery.setAssignedAgent(agent);
        delivery.setDispatcher(dispatcher);
        delivery.setStatus(DeliveryStatus.ASSIGNED);
        delivery.setAssignedAt(Instant.now());
        delivery.getOrder().setStatus(OrderStatus.IN_DELIVERY);
        orderRepository.save(delivery.getOrder());
        return toResponse(deliveryRepository.save(delivery));
    }

    @Transactional
    public DeliveryResponse reassignDelivery(UUID deliveryId, AssignDeliveryRequest request, UserPrincipal dispatcherPrincipal) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found"));
        if (delivery.getStatus() == DeliveryStatus.DELIVERED || delivery.getStatus() == DeliveryStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot reassign delivery in status " + delivery.getStatus());
        }
        User newAgent = userRepository.findById(request.agentId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Agent not found"));
        if (newAgent.getRole() != Role.DELIVERY_AGENT || !newAgent.isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Target user is not an active delivery agent");
        }
        User dispatcher = userRepository.findById(dispatcherPrincipal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dispatcher not found"));

        delivery.setAssignedAgent(newAgent);
        delivery.setDispatcher(dispatcher);
        delivery.setStatus(DeliveryStatus.ASSIGNED);
        delivery.setAssignedAt(Instant.now());
        return toResponse(deliveryRepository.save(delivery));
    }

    @Transactional
    public DeliveryResponse updateStatus(UUID deliveryId, UpdateDeliveryStatusRequest request) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found"));
        delivery.setStatus(request.status());
        if (request.status() == DeliveryStatus.PICKED_UP || request.status() == DeliveryStatus.IN_TRANSIT) {
            delivery.getOrder().setStatus(OrderStatus.IN_DELIVERY);
            orderRepository.save(delivery.getOrder());
        }
        return toResponse(deliveryRepository.save(delivery));
    }

    @Transactional
    public DeliveryResponse completeDelivery(UUID deliveryId, CompleteDeliveryRequest request) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found"));
        delivery.setStatus(DeliveryStatus.DELIVERED);
        delivery.setProofOfDelivery(request.proofOfDelivery().trim());
        delivery.setCompletedAt(Instant.now());
        delivery.getOrder().setStatus(OrderStatus.DELIVERED);
        orderRepository.save(delivery.getOrder());
        return toResponse(deliveryRepository.save(delivery));
    }

    @Transactional
    public DeliveryResponse failDelivery(UUID deliveryId, FailDeliveryRequest request) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found"));
        delivery.setStatus(DeliveryStatus.FAILED);
        delivery.setFailureReason(request.failureReason().trim());
        return toResponse(deliveryRepository.save(delivery));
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
                delivery.getCompletedAt(),
                delivery.getCreatedAt(),
                delivery.getUpdatedAt()
        );
    }
}
