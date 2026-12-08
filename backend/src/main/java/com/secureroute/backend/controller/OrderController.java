package com.secureroute.backend.controller;

import com.secureroute.backend.dto.OrderDtos.*;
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
    public List<OrderResponse> listOrders() {
        return orderService.listOrders();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','ADMIN')")
    public OrderResponse getOrder(@PathVariable UUID id) {
        return orderService.getOrder(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','ADMIN')")
    public OrderResponse updateOrder(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateOrderRequest request
    ) {
        return orderService.updateOrder(id, request);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','ADMIN')")
    public OrderResponse cancelOrder(
            @PathVariable UUID id,
            @RequestBody(required = false) CancelOrderRequest request
    ) {
        return orderService.cancelOrder(id, request);
    }
}
