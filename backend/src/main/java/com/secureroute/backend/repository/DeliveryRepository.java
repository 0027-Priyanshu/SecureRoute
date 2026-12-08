package com.secureroute.backend.repository;

import com.secureroute.backend.domain.Delivery;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeliveryRepository extends JpaRepository<Delivery, UUID> {
    Optional<Delivery> findByOrderId(UUID orderId);
    List<Delivery> findByAssignedAgentIdOrderByCreatedAtDesc(UUID assignedAgentId);
    List<Delivery> findAllByOrderByCreatedAtDesc();
}
