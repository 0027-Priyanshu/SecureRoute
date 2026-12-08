package com.secureroute.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "secureroute.jwt")
public record JwtProperties(
        String secret,
        long expirationMs
) {}
