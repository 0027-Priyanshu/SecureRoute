package com.secureroute.backend.repository;

import com.secureroute.backend.domain.Delivery;
import com.secureroute.backend.domain.DeliveryStatus;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeliveryRepository extends JpaRepository<Delivery, UUID>, JpaSpecificationExecutor<Delivery> {

    @Override
    @EntityGraph(attributePaths = {"order", "order.customer", "assignedAgent"})
    @NonNull Optional<Delivery> findById(@NonNull UUID id);

    @Override
    @EntityGraph(attributePaths = {"order", "order.customer", "assignedAgent"})
    @NonNull Page<Delivery> findAll(@Nullable Specification<Delivery> spec, @NonNull Pageable pageable);

    @EntityGraph(attributePaths = {"order", "order.customer", "assignedAgent"})
    Optional<Delivery> findByOrderId(UUID orderId);

    @Query("SELECT d FROM Delivery d LEFT JOIN FETCH d.assignedAgent WHERE d.order.id IN :orderIds")
    List<Delivery> findByOrderIdInWithAgent(@Param("orderIds") List<UUID> orderIds);

    @EntityGraph(attributePaths = {"order", "order.customer", "assignedAgent"})
    Page<Delivery> findByAssignedAgentIdOrderByCreatedAtDesc(UUID assignedAgentId, Pageable pageable);

    @EntityGraph(attributePaths = {"order", "order.customer", "assignedAgent"})
    Page<Delivery> findAllByOrderByCreatedAtDesc(Pageable pageable);

    List<Delivery> findByStatusAndCreatedAtBefore(DeliveryStatus status, Instant cutoff);
}
