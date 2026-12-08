package com.secureroute.backend.service;

import com.secureroute.backend.audit.AuditService;
import com.secureroute.backend.domain.Delivery;
import com.secureroute.backend.domain.DeliveryStatus;
import com.secureroute.backend.domain.OrderStatus;
import com.secureroute.backend.repository.DeliveryRepository;
import com.secureroute.backend.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class SystemReconciliationService {

    private final DeliveryRepository deliveryRepository;
    private final OrderRepository orderRepository;
    private final AuditService auditService;

    public SystemReconciliationService(
            DeliveryRepository deliveryRepository,
            OrderRepository orderRepository,
            AuditService auditService
    ) {
        this.deliveryRepository = deliveryRepository;
        this.orderRepository = orderRepository;
        this.auditService = auditService;
    }

    @Transactional
    public int expireStalePendingDeliveries(Instant cutoff) {
        List<Delivery> pending = deliveryRepository.findByStatusAndCreatedAtBefore(
                DeliveryStatus.PENDING_ASSIGNMENT, cutoff
        );
        int updated = 0;
        for (Delivery delivery : pending) {
            Map<String, Object> prev = DeliveryService.snapshot(delivery);
            delivery.setStatus(DeliveryStatus.CANCELLED);
            delivery.setFailureReason("System timeout: unassigned past SLA cutoff");
            deliveryRepository.save(delivery);
            auditService.recordSystem(
                    "DELIVERY",
                    delivery.getId().toString(),
                    "SYSTEM_DELIVERY_EXPIRED",
                    prev,
                    DeliveryService.snapshot(delivery)
            );

            Map<String, Object> prevOrder = OrderService.snapshot(delivery.getOrder());
            delivery.getOrder().setStatus(OrderStatus.CANCELLED);
            orderRepository.save(delivery.getOrder());
            auditService.recordSystem(
                    "ORDER",
                    delivery.getOrder().getId().toString(),
                    "SYSTEM_ORDER_EXPIRED",
                    prevOrder,
                    OrderService.snapshot(delivery.getOrder())
            );
            updated++;
        }
        return updated;
    }
}
