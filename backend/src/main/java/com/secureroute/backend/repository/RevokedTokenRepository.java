package com.secureroute.backend.repository;

import com.secureroute.backend.domain.RevokedToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;

public interface RevokedTokenRepository extends JpaRepository<RevokedToken, String> {
    boolean existsByJti(String jti);
    void deleteByExpiresAtBefore(Instant cutoff);
}
