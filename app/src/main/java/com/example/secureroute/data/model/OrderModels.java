package com.example.secureroute.data.model;

import java.math.BigDecimal;

public final class OrderModels {
    private OrderModels() {}

    public static class CreateOrderRequest {
        public final String pickupAddress;
        public final String deliveryAddress;
        public final String recipientName;
        public final String recipientPhone;
        public final String packageDescription;
        public final BigDecimal weightKg;
        public final String notes;

        public CreateOrderRequest(
                String pickupAddress,
                String deliveryAddress,
                String recipientName,
                String recipientPhone,
                String packageDescription,
                BigDecimal weightKg,
                String notes
        ) {
            this.pickupAddress = pickupAddress;
            this.deliveryAddress = deliveryAddress;
            this.recipientName = recipientName;
            this.recipientPhone = recipientPhone;
            this.packageDescription = packageDescription;
            this.weightKg = weightKg;
            this.notes = notes;
        }
    }

    public static class UpdateOrderRequest {
        public final String pickupAddress;
        public final String deliveryAddress;
        public final String recipientName;
        public final String recipientPhone;
        public final String packageDescription;
        public final BigDecimal weightKg;
        public final String notes;

        public UpdateOrderRequest(
                String pickupAddress,
                String deliveryAddress,
                String recipientName,
                String recipientPhone,
                String packageDescription,
                BigDecimal weightKg,
                String notes
        ) {
            this.pickupAddress = pickupAddress;
            this.deliveryAddress = deliveryAddress;
            this.recipientName = recipientName;
            this.recipientPhone = recipientPhone;
            this.packageDescription = packageDescription;
            this.weightKg = weightKg;
            this.notes = notes;
        }
    }

    public static class CancelOrderRequest {
        public final String reason;

        public CancelOrderRequest(String reason) {
            this.reason = reason;
        }
    }

    public static class DeliverySummaryDto {
        public String id;
        public String status;
        public String assignedAgentId;
        public String assignedAgentName;
        public String failureReason;
        public String proofOfDelivery;
        public String assignedAt;
        public String pickedUpAt;
        public String inTransitAt;
        public String completedAt;
        public String createdAt;
        public String updatedAt;
    }

    public static class OrderDto {
        public String id;
        public String trackingCode;
        public String customerId;
        public String customerEmail;
        public String pickupAddress;
        public String deliveryAddress;
        public String recipientName;
        public String recipientPhone;
        public String packageDescription;
        public BigDecimal weightKg;
        public String status;
        public String notes;
        public String createdAt;
        public String updatedAt;
        public DeliverySummaryDto delivery;
    }

    public static class OrderDashboardSummary {
        public long totalOrders;
        public long createdCount;
        public long confirmedCount;
        public long inDeliveryCount;
        public long deliveredCount;
        public long cancelledCount;
        public long activeDeliveryCount;
        public long unassignedCount;
        public long pendingAssignmentCount;
        public long assignedCount;
        public long pickedUpCount;
        public long inTransitCount;
        public long failedDeliveryCount;
    }
}
