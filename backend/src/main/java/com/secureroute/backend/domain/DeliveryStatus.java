package com.secureroute.backend.domain;

public enum DeliveryStatus {
    PENDING_ASSIGNMENT,
    ASSIGNED,
    PICKED_UP,
    IN_TRANSIT,
    DELIVERED,
    FAILED,
    CANCELLED
}
