package com.example.secureroute.data.model;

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
        public String completedAt;
        public String createdAt;
        public String updatedAt;
    }
}
