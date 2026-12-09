package com.secureroute.backend.repository;

import com.secureroute.backend.domain.Role;
import com.secureroute.backend.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<User> findByRoleAndActiveTrue(Role role);

    @Query("""
            SELECT u.id, u.fullName, u.email, COUNT(d.id)
            FROM User u
            LEFT JOIN Delivery d ON d.assignedAgent = u
                AND d.status IN (
                    com.secureroute.backend.domain.DeliveryStatus.ASSIGNED,
                    com.secureroute.backend.domain.DeliveryStatus.PICKED_UP,
                    com.secureroute.backend.domain.DeliveryStatus.IN_TRANSIT
                )
            WHERE u.role = com.secureroute.backend.domain.Role.DELIVERY_AGENT
              AND u.active = true
            GROUP BY u.id, u.fullName, u.email
            ORDER BY COUNT(d.id) ASC, u.fullName ASC
            """)
    List<Object[]> findActiveAgentsWithWorkload();
}
