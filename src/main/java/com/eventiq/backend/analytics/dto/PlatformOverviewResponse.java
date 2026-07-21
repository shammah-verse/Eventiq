package com.eventiq.backend.analytics.dto;

import java.math.BigDecimal;

public record PlatformOverviewResponse(
        long activeUsers,
        long verifiedVendors,
        long pendingVendorVerifications,
        long openLeads,
        long unlockedLeads,
        BigDecimal totalUnlockRevenue,
        BigDecimal totalWalletBalance
) {
}
