package com.secureroute.backend.config;

import jakarta.annotation.PostConstruct;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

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
            String lower = secret.toLowerCase(Locale.ROOT);
            if (secret.startsWith(KNOWN_DEV_SECRET_PREFIX)
                    || lower.contains("change-me")
                    || lower.contains("replace-with")) {
                throw new IllegalStateException("Default or placeholder JWT secret cannot be used in hardened environments");
            }
            if (secret.chars().distinct().count() < 12) {
                throw new IllegalStateException("JWT secret lacks minimum character entropy for hardened environments");
            }
            if (Boolean.parseBoolean(environment.getProperty("secureroute.seed.enabled", "false"))) {
                throw new IllegalStateException("DevDataSeeder must be disabled in production");
            }
            if (hardeningProperties.allowedCorsOrigins() != null
                    && hardeningProperties.allowedCorsOrigins().contains("*")) {
                throw new IllegalStateException("Wildcard CORS origin '*' is prohibited in hardened environments");
            }
        }
        if (isProd) {
            String dbUrl = environment.getProperty("spring.datasource.url", "");
            String dbUser = environment.getProperty("spring.datasource.username", "");
            String dbPassword = environment.getProperty("spring.datasource.password", "");
            if (dbUrl.isBlank() || dbUser.isBlank() || dbPassword.isBlank()) {
                throw new IllegalStateException("Production database URL, username, and non-empty password are required");
            }
            if (Boolean.parseBoolean(environment.getProperty("spring.jpa.show-sql", "false"))) {
                throw new IllegalStateException("spring.jpa.show-sql must be false in production");
            }
        }
    }
}
