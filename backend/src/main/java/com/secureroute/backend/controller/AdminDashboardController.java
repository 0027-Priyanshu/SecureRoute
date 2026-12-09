package com.secureroute.backend.controller;

import com.secureroute.backend.dto.AdminDtos.AdminDashboardSummary;
import com.secureroute.backend.service.UserAdminService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminDashboardController {

    private final UserAdminService userAdminService;

    public AdminDashboardController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    @GetMapping("/summary")
    public AdminDashboardSummary getSummary() {
        return userAdminService.getDashboardSummary();
    }
}
