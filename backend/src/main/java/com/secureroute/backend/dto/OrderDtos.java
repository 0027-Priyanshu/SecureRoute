package com.secureroute.backend.dto;

import com.secureroute.backend.domain.OrderStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class OrderDtos {

    private OrderDtos() {}

    public record CreateOrderRequest(
            @NotBlank String pickupAddress,
            @NotBlank String deliveryAddress,
            @NotBlank String recipientName,
            @NotBlank String recipientPhone,
            @NotBlank String packageDescription,
            @NotNull @DecimalMin("0.1") BigDecimal weightKg,
            String notes
    ) {}

    public record UpdateOrderRequest(
            @NotBlank String pickupAddress,
            @NotBlank String deliveryAddress,
            @NotBlank String recipientName,
            @NotBlank String recipientPhone,
            @NotBlank String packageDescription,
            @NotNull @DecimalMin("0.1") BigDecimal weightKg,
            String notes
    ) {}

    public record CancelOrderRequest(
            String reason
    ) {}

    public record OrderResponse(
            UUID id,
            String trackingCode,
            UUID customerId,
            String customerEmail,
            String pickupAddress,
            String deliveryAddress,
            String recipientName,
            String recipientPhone,
            String packageDescription,
            BigDecimal weightKg,
            OrderStatus status,
            String notes,
            Instant createdAt,
            Instant updatedAt
    ) {}
}
