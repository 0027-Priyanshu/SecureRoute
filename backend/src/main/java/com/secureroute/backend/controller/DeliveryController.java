package com.secureroute.backend.controller;

import com.secureroute.backend.domain.DeliveryStatus;
import com.secureroute.backend.dto.DeliveryDtos.*;
import com.secureroute.backend.dto.PageResult;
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
    public List<DeliveryResponse> listDeliveries(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return deliveryService.listDeliveries(principal, page, size);
    }

    @GetMapping("/paged")
    @PreAuthorize("hasAnyRole('DISPATCHER','DELIVERY_AGENT','ADMIN')")
    public PageResult<DeliveryResponse> listDeliveriesPaged(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) DeliveryStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return deliveryService.listDeliveriesPaged(principal, status, search, page, size);
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('DISPATCHER','DELIVERY_AGENT','ADMIN')")
    public DeliveryDashboardSummary getDeliverySummary(@AuthenticationPrincipal UserPrincipal principal) {
        return deliveryService.getDashboardSummary(principal);
    }

    @GetMapping("/agents")
    @PreAuthorize("hasAnyRole('DISPATCHER','ADMIN')")
    public List<AgentOptionResponse> listAvailableAgents() {
        return deliveryService.listAvailableAgents();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','DELIVERY_AGENT','ADMIN')")
    public DeliveryResponse getDelivery(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return deliveryService.getDelivery(id, principal);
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
    @PreAuthorize("hasAnyRole('DELIVERY_AGENT','ADMIN')")
    public DeliveryResponse updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateDeliveryStatusRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return deliveryService.updateStatus(id, request, principal);
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('DELIVERY_AGENT','ADMIN')")
    public DeliveryResponse completeDelivery(
            @PathVariable UUID id,
            @Valid @RequestBody CompleteDeliveryRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return deliveryService.completeDelivery(id, request, principal);
    }

    @PostMapping("/{id}/fail")
    @PreAuthorize("hasAnyRole('DELIVERY_AGENT','ADMIN')")
    public DeliveryResponse failDelivery(
            @PathVariable UUID id,
            @Valid @RequestBody FailDeliveryRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return deliveryService.failDelivery(id, request, principal);
    }
}
