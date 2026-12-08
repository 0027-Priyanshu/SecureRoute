package com.secureroute.backend.config;

import jakarta.annotation.PostConstruct;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

@Component
public class ProductionSafetyValidator {

    private static final String KNOWN_DEV_SECRET_PREFIX = "secureroute-local-dev";

    private final JwtProperties jwtProperties;
    private final SecurityHardeningProperties hardeningProperties;
    private final Environment environment;

    public ProductionSafetyValidator(
            JwtProperties jwtProperties,
            SecurityHardeningProperties hardeningProperties,
            Environment environment
    ) {
        this.jwtProperties = jwtProperties;
        this.hardeningProperties = hardeningProperties;
        this.environment = environment;
    }

    @PostConstruct
    void validate() {
        String secret = jwtProperties.secret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("secureroute.jwt.secret must be at least 32 bytes");
        }
        boolean isProd = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (isProd || hardeningProperties.enforceStrongSecrets()) {
            if (secret.startsWith(KNOWN_DEV_SECRET_PREFIX) || secret.contains("change-me")) {
                throw new IllegalStateException("Default development JWT secret cannot be used in production");
            }
            if (Boolean.parseBoolean(environment.getProperty("secureroute.seed.enabled", "false"))) {
                throw new IllegalStateException("DevDataSeeder must be disabled in production");
            }
        }
    }
}
