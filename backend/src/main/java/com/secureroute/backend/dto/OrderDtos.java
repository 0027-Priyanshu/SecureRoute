package com.secureroute.backend.dto;

import com.secureroute.backend.domain.OrderStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class OrderDtos {

    private OrderDtos() {}

    public record CreateOrderRequest(
            @NotBlank @Size(max = 500) String pickupAddress,
            @NotBlank @Size(max = 500) String deliveryAddress,
            @NotBlank @Size(max = 150) String recipientName,
            @NotBlank @Size(max = 40) String recipientPhone,
            @NotBlank @Size(max = 500) String packageDescription,
            @NotNull @DecimalMin("0.1") @DecimalMax("5000.0") BigDecimal weightKg,
            @Size(max = 1000) String notes
    ) {}

    public record UpdateOrderRequest(
            @NotBlank @Size(max = 500) String pickupAddress,
            @NotBlank @Size(max = 500) String deliveryAddress,
            @NotBlank @Size(max = 150) String recipientName,
            @NotBlank @Size(max = 40) String recipientPhone,
            @NotBlank @Size(max = 500) String packageDescription,
            @NotNull @DecimalMin("0.1") @DecimalMax("5000.0") BigDecimal weightKg,
            @Size(max = 1000) String notes
    ) {}

    public record CancelOrderRequest(
            @Size(max = 500) String reason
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
