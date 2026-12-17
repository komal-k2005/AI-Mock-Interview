package com.mockinterview.backend.controller;

import com.mockinterview.backend.service.AuthContextService;
import com.mockinterview.backend.service.DashboardService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;
    private final AuthContextService authContextService;

    public DashboardController(DashboardService dashboardService, AuthContextService authContextService) {
        this.dashboardService = dashboardService;
        this.authContextService = authContextService;
    }

    @GetMapping
    public ResponseEntity<?> getDashboardData(HttpServletRequest httpRequest) {
        String userId = authContextService.resolveUserId(httpRequest);
        return ResponseEntity.ok(dashboardService.getDashboardData(userId));
    }
}
