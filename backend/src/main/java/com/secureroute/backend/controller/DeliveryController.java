package com.secureroute.backend.controller;

import com.secureroute.backend.dto.DeliveryDtos.*;
import com.secureroute.backend.security.UserPrincipal;
import com.secureroute.backend.service.DeliveryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/deliveries")
public class DeliveryController {

    private final DeliveryService deliveryService;

    public DeliveryController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('DISPATCHER','ADMIN')")
    public DeliveryResponse createDelivery(
            @Valid @RequestBody CreateDeliveryRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return deliveryService.createDelivery(request, principal);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('DISPATCHER','DELIVERY_AGENT','ADMIN')")
    public List<DeliveryResponse> listDeliveries() {
        return deliveryService.listDeliveries();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','DELIVERY_AGENT','ADMIN')")
    public DeliveryResponse getDelivery(@PathVariable UUID id) {
        return deliveryService.getDelivery(id);
    }

    @PostMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('DISPATCHER','ADMIN')")
    public DeliveryResponse assignDelivery(
            @PathVariable UUID id,
            @Valid @RequestBody AssignDeliveryRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return deliveryService.assignDelivery(id, request, principal);
    }

    @PostMapping("/{id}/reassign")
    @PreAuthorize("hasAnyRole('DISPATCHER','ADMIN')")
    public DeliveryResponse reassignDelivery(
            @PathVariable UUID id,
            @Valid @RequestBody AssignDeliveryRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return deliveryService.reassignDelivery(id, request, principal);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('DELIVERY_AGENT','DISPATCHER','ADMIN')")
    public DeliveryResponse updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateDeliveryStatusRequest request
    ) {
        return deliveryService.updateStatus(id, request);
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('DELIVERY_AGENT','ADMIN')")
    public DeliveryResponse completeDelivery(
            @PathVariable UUID id,
            @Valid @RequestBody CompleteDeliveryRequest request
    ) {
        return deliveryService.completeDelivery(id, request);
    }

    @PostMapping("/{id}/fail")
    @PreAuthorize("hasAnyRole('DELIVERY_AGENT','ADMIN')")
    public DeliveryResponse failDelivery(
            @PathVariable UUID id,
            @Valid @RequestBody FailDeliveryRequest request
    ) {
        return deliveryService.failDelivery(id, request);
    }
}
