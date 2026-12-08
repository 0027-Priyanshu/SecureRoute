package com.secureroute.backend.dto;

import com.secureroute.backend.domain.DeliveryStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class DeliveryDtos {

    private DeliveryDtos() {}

    public record CreateDeliveryRequest(
            @NotNull UUID orderId
    ) {}

    public record AssignDeliveryRequest(
            @NotNull UUID agentId
    ) {}

    public record UpdateDeliveryStatusRequest(
            @NotNull DeliveryStatus status
    ) {}

    public record CompleteDeliveryRequest(
            @NotBlank @Size(max = 500) String proofOfDelivery
    ) {}

    public record FailDeliveryRequest(
            @NotBlank @Size(max = 500) String failureReason
    ) {}

    public record DeliveryResponse(
            UUID id,
            UUID orderId,
            String trackingCode,
            String pickupAddress,
            String deliveryAddress,
            String recipientName,
            String recipientPhone,
            UUID assignedAgentId,
            String assignedAgentName,
            UUID dispatcherId,
            DeliveryStatus status,
            String failureReason,
            String proofOfDelivery,
            Instant assignedAt,
            Instant completedAt,
            Instant createdAt,
            Instant updatedAt
    ) {}
}
