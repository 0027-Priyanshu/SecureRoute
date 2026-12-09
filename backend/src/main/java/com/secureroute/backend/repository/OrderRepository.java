package com.secureroute.backend.repository;

import com.secureroute.backend.domain.Order;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID>, JpaSpecificationExecutor<Order> {

    @Override
    @EntityGraph(attributePaths = {"customer"})
    @NonNull Optional<Order> findById(@NonNull UUID id);

    @Override
    @EntityGraph(attributePaths = {"customer"})
    @NonNull Page<Order> findAll(@Nullable Specification<Order> spec, @NonNull Pageable pageable);

    @EntityGraph(attributePaths = {"customer"})
    Page<Order> findByCustomerIdOrderByCreatedAtDesc(UUID customerId, Pageable pageable);

    @EntityGraph(attributePaths = {"customer"})
    Page<Order> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Optional<Order> findByTrackingCode(String trackingCode);
}
