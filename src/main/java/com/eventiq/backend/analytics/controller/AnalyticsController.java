package com.eventiq.backend.analytics.controller;

import com.eventiq.backend.analytics.dto.PlatformOverviewResponse;
import com.eventiq.backend.analytics.dto.VendorDashboardResponse;
import com.eventiq.backend.analytics.service.AnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Analytics", description = "Aggregated stats for admin and vendor dashboards")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/api/v1/admin/analytics/overview")
    @PreAuthorize("hasAuthority('AUDIT_VIEW')")
    @Operation(summary = "Platform-wide aggregate stats")
    public ResponseEntity<PlatformOverviewResponse> platformOverview() {
        return ResponseEntity.ok(analyticsService.platformOverview());
    }

    @GetMapping("/api/v1/vendors/me/dashboard")
    @PreAuthorize("hasRole('VENDOR')")
    @Operation(summary = "The current vendor's own performance dashboard")
    public ResponseEntity<VendorDashboardResponse> vendorDashboard(Authentication authentication) {
        return ResponseEntity.ok(analyticsService.vendorDashboard((UUID) authentication.getPrincipal()));
    }
}
