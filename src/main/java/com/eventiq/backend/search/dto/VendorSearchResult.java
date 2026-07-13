package com.eventiq.backend.search.dto;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

/**
 * A deliberately narrower shape than VendorProfileResponse: search results
 * are what an unauthenticated or browsing user sees across many vendors at
 * once, so bio/serviceAreaRadius and other profile-detail fields are left
 * out here and fetched via GET /api/v1/vendors/{id} when the user drills
 * into one result.
 */
public record VendorSearchResult(
        UUID id,
        String businessName,
        Set<String> categories,
        String county,
        BigDecimal ratingAvg,
        int ratingCount
) {
}
