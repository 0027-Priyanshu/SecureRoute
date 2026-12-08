package com.secureroute.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "secureroute.security")
public record SecurityHardeningProperties(
        List<String> allowedCorsOrigins,
        int loginRateLimitPerMinute,
        int registerRateLimitPerMinute,
        boolean enforceStrongSecrets
) {}
