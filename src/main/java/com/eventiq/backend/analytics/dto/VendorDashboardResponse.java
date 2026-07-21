package com.eventiq.backend.analytics.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record VendorDashboardResponse(
        UUID vendorId,
        BigDecimal ratingAvg,
        int ratingCount,
        long leadsUnlocked,
        BigDecimal totalSpentOnUnlocks,
        long activeDisputes
) {
}
