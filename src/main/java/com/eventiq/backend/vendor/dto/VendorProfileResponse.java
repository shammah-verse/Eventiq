package com.eventiq.backend.vendor.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record VendorProfileResponse(
        UUID id,
        UUID userId,
        String businessName,
        Set<String> categories,
        String bio,
        String county,
        Double latitude,
        Double longitude,
        Integer serviceAreaRadiusKm,
        String verificationStatus,
        BigDecimal ratingAvg,
        int ratingCount,
        Instant createdAt
) {
}
