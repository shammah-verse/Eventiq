package com.eventiq.backend.matching.controller;

import com.eventiq.backend.matching.dto.MatchedLeadResult;
import com.eventiq.backend.matching.service.VendorMatchingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/matching")
@RequiredArgsConstructor
@PreAuthorize("hasRole('VENDOR')")
@Tag(name = "Matching", description = "Distance-ranked, availability-filtered lead browsing for vendors")
public class MatchingController {

    private final VendorMatchingService vendorMatchingService;

    @GetMapping("/leads")
    @Operation(summary = "Browse OPEN leads near the current vendor, ranked by distance and filtered by availability")
    public ResponseEntity<List<MatchedLeadResult>> nearbyLeads(
            @RequestParam(required = false) Integer limit, Authentication authentication) {
        var results = vendorMatchingService.findNearbyOpenLeads((UUID) authentication.getPrincipal(), limit);
        return ResponseEntity.ok(results);
    }
}
