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

    @Test
    void prodProfileRejectsDefaultDevSecret() {
        MockEnvironment env = new MockEnvironment().withProperty("secureroute.seed.enabled", "false");
        env.setActiveProfiles("prod");
        ProductionSafetyValidator validator = new ProductionSafetyValidator(
                new JwtProperties("secureroute-local-dev-jwt-secret-key-2026-change-me", 900_000L),
                new SecurityHardeningProperties(List.of(), 5, 5, true),
                env
        );
        assertThrows(IllegalStateException.class, () -> invokeValidate(validator));
    }

    @Test
    void prodProfileRejectsEnabledDevSeeder() {
        MockEnvironment env = new MockEnvironment().withProperty("secureroute.seed.enabled", "true");
        env.setActiveProfiles("prod");
        ProductionSafetyValidator validator = new ProductionSafetyValidator(
                new JwtProperties("a-very-strong-production-random-secret-key-64-bytes-long-value", 900_000L),
                new SecurityHardeningProperties(List.of(), 5, 5, true),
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
    void prodProfileAcceptsStrongSecretAndDisabledSeeder() {
        MockEnvironment env = new MockEnvironment().withProperty("secureroute.seed.enabled", "false");
        env.setActiveProfiles("prod");
        ProductionSafetyValidator validator = new ProductionSafetyValidator(
                new JwtProperties("a-very-strong-production-random-secret-key-64-bytes-long-value", 900_000L),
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
