package com.example.secureroute.data.model;

import java.math.BigDecimal;

public final class DeliveryModels {
    private DeliveryModels() {}

    public static class CreateDeliveryRequest {
        public final String orderId;

        public CreateDeliveryRequest(String orderId) {
            this.orderId = orderId;
        }
    }

    public static class AssignDeliveryRequest {
        public final String agentId;

        public AssignDeliveryRequest(String agentId) {
            this.agentId = agentId;
        }
    }

    public static class UpdateDeliveryStatusRequest {
        public final String status;

        public UpdateDeliveryStatusRequest(String status) {
            this.status = status;
        }
    }

    public static class CompleteDeliveryRequest {
        public final String proofOfDelivery;

        public CompleteDeliveryRequest(String proofOfDelivery) {
            this.proofOfDelivery = proofOfDelivery;
        }
    }

    public static class FailDeliveryRequest {
        public final String failureReason;

        public FailDeliveryRequest(String failureReason) {
            this.failureReason = failureReason;
        }
    }

    public static class DeliveryDto {
        public String id;
        public String orderId;
        public String trackingCode;
        public String pickupAddress;
        public String deliveryAddress;
        public String recipientName;
        public String recipientPhone;
        public String assignedAgentId;
        public String assignedAgentName;
        public String dispatcherId;
        public String status;
        public String failureReason;
        public String proofOfDelivery;
        public String assignedAt;
        public String pickedUpAt;
        public String inTransitAt;
        public String completedAt;
        public String createdAt;
        public String updatedAt;
        public String packageDescription;
        public BigDecimal weightKg;
        public String notes;
        public String customerEmail;
    }

    public static class AgentOptionDto {
        public String id;
        public String fullName;
        public String email;
        public long activeDeliveryCount;
    }

    public static class DeliveryDashboardSummary {
        public long totalDeliveries;
        public long pendingAssignmentCount;
        public long assignedCount;
        public long pickedUpCount;
        public long inTransitCount;
        public long deliveredCount;
        public long failedCount;
        public long cancelledCount;
    }
}
