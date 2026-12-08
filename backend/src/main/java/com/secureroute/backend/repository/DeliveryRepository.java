package com.secureroute.backend.repository;

import com.secureroute.backend.domain.Delivery;
import com.secureroute.backend.domain.DeliveryStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeliveryRepository extends JpaRepository<Delivery, UUID> {
    Optional<Delivery> findByOrderId(UUID orderId);
    Page<Delivery> findByAssignedAgentIdOrderByCreatedAtDesc(UUID assignedAgentId, Pageable pageable);
    Page<Delivery> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<Delivery> findByStatusAndCreatedAtBefore(DeliveryStatus status, Instant cutoff);
}
