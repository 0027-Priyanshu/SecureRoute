package com.secureroute.backend;

import com.secureroute.backend.config.JwtProperties;
import com.secureroute.backend.config.ProductionSafetyValidator;
import com.secureroute.backend.config.SecurityHardeningProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProductionSafetyValidatorTest {

    private static final String STRONG_SECRET = "9fA7xQ2mLp8VzK4nR6wT1yB5dH3jN8cX0eU2sW4qP6rM9vZ";

    private MockEnvironment baseProdEnv() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("secureroute.seed.enabled", "false")
                .withProperty("spring.datasource.url", "jdbc:postgresql://postgres.railway.internal:5432/secureroute")
                .withProperty("spring.datasource.username", "secureroute_app")
                .withProperty("spring.datasource.password", "strong-db-password-value")
                .withProperty("spring.jpa.show-sql", "false");
        env.setActiveProfiles("prod");
        return env;
    }

    @Test
    void prodProfileRejectsDefaultDevSecret() {
        MockEnvironment env = baseProdEnv();
        ProductionSafetyValidator validator = new ProductionSafetyValidator(
                new JwtProperties("secureroute-local-dev-jwt-secret-key-2026-change-me", 900_000L),
                new SecurityHardeningProperties(List.of(), 5, 5, true),
                env
        );
        assertThrows(IllegalStateException.class, () -> invokeValidate(validator));
    }

    @Test
    void prodProfileRejectsLowEntropySecret() {
        MockEnvironment env = baseProdEnv();
        ProductionSafetyValidator validator = new ProductionSafetyValidator(
                new JwtProperties("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", 900_000L),
                new SecurityHardeningProperties(List.of(), 5, 5, true),
                env
        );
        assertThrows(IllegalStateException.class, () -> invokeValidate(validator));
    }

    @Test
    void prodProfileRejectsEnabledDevSeeder() {
        MockEnvironment env = baseProdEnv().withProperty("secureroute.seed.enabled", "true");
        ProductionSafetyValidator validator = new ProductionSafetyValidator(
                new JwtProperties(STRONG_SECRET, 900_000L),
                new SecurityHardeningProperties(List.of(), 5, 5, true),
                env
        );
        assertThrows(IllegalStateException.class, () -> invokeValidate(validator));
    }

    @Test
    void prodProfileRejectsBlankDatabasePassword() {
        MockEnvironment env = baseProdEnv().withProperty("spring.datasource.password", "");
        ProductionSafetyValidator validator = new ProductionSafetyValidator(
                new JwtProperties(STRONG_SECRET, 900_000L),
                new SecurityHardeningProperties(List.of(), 5, 5, true),
                env
        );
        assertThrows(IllegalStateException.class, () -> invokeValidate(validator));
    }

    @Test
    void prodProfileRejectsShowSqlEnabled() {
        MockEnvironment env = baseProdEnv().withProperty("spring.jpa.show-sql", "true");
        ProductionSafetyValidator validator = new ProductionSafetyValidator(
                new JwtProperties(STRONG_SECRET, 900_000L),
                new SecurityHardeningProperties(List.of(), 5, 5, true),
                env
        );
        assertThrows(IllegalStateException.class, () -> invokeValidate(validator));
    }

    @Test
    void prodProfileRejectsWildcardCors() {
        MockEnvironment env = baseProdEnv();
        ProductionSafetyValidator validator = new ProductionSafetyValidator(
                new JwtProperties(STRONG_SECRET, 900_000L),
                new SecurityHardeningProperties(List.of("*"), 5, 5, true),
                env
        );
        assertThrows(IllegalStateException.class, () -> invokeValidate(validator));
    }

    @Test
    void shortSecretIsRejectedInAnyProfile() {
        MockEnvironment env = new MockEnvironment();
        ProductionSafetyValidator validator = new ProductionSafetyValidator(
                new JwtProperties("too-short", 900_000L),
                new SecurityHardeningProperties(List.of(), 5, 5, false),
                env
        );
        assertThrows(IllegalStateException.class, () -> invokeValidate(validator));
    }

    @Test
    void prodProfileAcceptsStrongSecretNonEmptyDbPasswordAndDisabledSeeder() {
        MockEnvironment env = baseProdEnv();
        ProductionSafetyValidator validator = new ProductionSafetyValidator(
                new JwtProperties(STRONG_SECRET, 900_000L),
                new SecurityHardeningProperties(List.of("https://app.secureroute.example"), 5, 5, true),
                env
        );
        assertDoesNotThrow(() -> invokeValidate(validator));
    }

    private void invokeValidate(ProductionSafetyValidator validator) throws Throwable {
        Method m = ProductionSafetyValidator.class.getDeclaredMethod("validate");
        m.setAccessible(true);
        try {
            m.invoke(validator);
        } catch (java.lang.reflect.InvocationTargetException ex) {
            throw ex.getTargetException();
        }
    }
}
