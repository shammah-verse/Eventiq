package com.eventiq.backend.search.controller;

import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.search.dto.VendorSearchResult;
import com.eventiq.backend.search.service.VendorSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Basic vendor search: category, county, and minimum rating filters only.
 * Distance/radius search is a Phase 3 concern once matching/ adds PostGIS
 * (per Section 10: "search/ (basic filters, no geo yet)").
 */
@RestController
@RequestMapping("/api/v1/search")
@RequiredArgsConstructor
@Tag(name = "Search", description = "Vendor discovery search (category, county, rating)")
public class SearchController {

    private final VendorSearchService vendorSearchService;

    @GetMapping("/vendors")
    @Operation(summary = "Search verified vendors by category, county, and minimum rating")
    public ResponseEntity<CursorPage<VendorSearchResult>> searchVendors(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String county,
            @RequestParam(required = false) BigDecimal minRating,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit) {
        var results = vendorSearchService.search(category, county, minRating, cursor, limit);
        return ResponseEntity.ok(results);
    }
}
