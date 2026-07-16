package com.eventiq.backend.analytics.service;

import com.eventiq.backend.analytics.dto.PlatformOverviewResponse;
import com.eventiq.backend.analytics.dto.VendorDashboardResponse;
import com.eventiq.backend.lead.entity.LeadStatus;
import com.eventiq.backend.lead.service.LeadService;
import com.eventiq.backend.user.entity.UserStatus;
import com.eventiq.backend.user.service.UserService;
import com.eventiq.backend.vendor.entity.VerificationStatus;
import com.eventiq.backend.vendor.service.VendorProfileService;
import com.eventiq.backend.wallet.service.WalletService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Every figure here is assembled by calling the owning module's own public
 * service methods (UserService.countByStatus, LeadService.countByStatus,
 * WalletService.getTotalPlatformBalance, ...) rather than analytics/
 * querying any repository directly — per Section 2's module boundary rule,
 * even a purely read-only reporting module doesn't get a pass on reaching
 * into another module's data layer. This service's only job is
 * orchestration and DTO assembly.
 */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final UserService userService;
    private final VendorProfileService vendorProfileService;
    private final LeadService leadService;
    private final WalletService walletService;

    public PlatformOverviewResponse platformOverview() {
        return new PlatformOverviewResponse(
                userService.countByStatus(UserStatus.ACTIVE),
                vendorProfileService.countByVerificationStatus(VerificationStatus.VERIFIED),
                vendorProfileService.countByVerificationStatus(VerificationStatus.PENDING),
                leadService.countByStatus(LeadStatus.OPEN),
                leadService.countByStatus(LeadStatus.UNLOCKED),
                leadService.getPlatformUnlockRevenue(),
                walletService.getTotalPlatformBalance());
    }

    public VendorDashboardResponse vendorDashboard(UUID vendorUserId) {
        var vendor = vendorProfileService.getByUserId(vendorUserId);
        var stats = leadService.getVendorUnlockStats(vendor.getId());
        return new VendorDashboardResponse(
                vendor.getId(), vendor.getRatingAvg(), vendor.getRatingCount(),
                stats.unlockCount(), stats.totalSpent(), stats.activeDisputeCount());
    }
}
