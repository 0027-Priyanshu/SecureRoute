package com.secureroute.backend.controller;

import com.secureroute.backend.domain.OrderStatus;
import com.secureroute.backend.dto.OrderDtos.*;
import com.secureroute.backend.dto.PageResult;
import com.secureroute.backend.security.UserPrincipal;
import com.secureroute.backend.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','ADMIN')")
    public OrderResponse createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return orderService.createOrder(request, principal);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','ADMIN')")
    public List<OrderResponse> listOrders(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return orderService.listOrders(principal, page, size);
    }

    @GetMapping("/paged")
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','ADMIN')")
    public PageResult<OrderResponse> listOrdersPaged(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean unassignedOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return orderService.listOrdersPaged(principal, status, search, unassignedOnly, page, size);
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','ADMIN')")
    public OrderDashboardSummary getOrderSummary(@AuthenticationPrincipal UserPrincipal principal) {
        return orderService.getDashboardSummary(principal);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','ADMIN')")
    public OrderResponse getOrder(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return orderService.getOrder(id, principal);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','ADMIN')")
    public OrderResponse updateOrder(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateOrderRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return orderService.updateOrder(id, request, principal);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','ADMIN')")
    public OrderResponse cancelOrder(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) CancelOrderRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return orderService.cancelOrder(id, request, principal);
    }
}
