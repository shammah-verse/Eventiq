package com.eventiq.backend.subscription.service;

import com.eventiq.backend.common.exception.BadRequestException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.subscription.entity.BillingCycle;
import com.eventiq.backend.subscription.entity.SubscriptionStatus;
import com.eventiq.backend.subscription.entity.SubscriptionTier;
import com.eventiq.backend.subscription.entity.VendorSubscription;
import com.eventiq.backend.subscription.repository.VendorSubscriptionRepository;
import com.eventiq.backend.vendor.entity.VendorProfile;
import com.eventiq.backend.vendor.service.VendorProfileService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SubscriptionService {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionService.class);

    private final VendorSubscriptionRepository vendorSubscriptionRepository;
    private final VendorProfileService vendorProfileService;

    @Transactional
    public VendorSubscription getOrCreateForVendorUser(UUID vendorUserId) {
        VendorProfile vendor = vendorProfileService.getByUserId(vendorUserId);
        return getOrCreateForProfile(vendor);
    }

    @Transactional
    public VendorSubscription subscribe(UUID vendorUserId, SubscriptionTier tier, BillingCycle billingCycle) {
        if (tier == SubscriptionTier.FREE) {
            throw new BadRequestException("USE_CANCEL_FOR_FREE_TIER", "Use the cancel endpoint to move to the FREE tier");
        }
        if (billingCycle == null) {
            throw new BadRequestException("BILLING_CYCLE_REQUIRED", "billingCycle is required for a paid tier");
        }

        VendorProfile vendor = vendorProfileService.getByUserId(vendorUserId);
        VendorSubscription subscription = getOrCreateForProfile(vendor);

        subscription.setTier(tier);
        subscription.setBillingCycle(billingCycle);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setStartedAt(Instant.now());
        subscription.setRenewsAt(Instant.now().plus(
                billingCycle == BillingCycle.MONTHLY ? 30 : 365, ChronoUnit.DAYS));
        subscription.setCancelledAt(null);

        VendorSubscription saved = vendorSubscriptionRepository.save(subscription);
        log.info("Vendor {} subscribed to {} ({}), renews {}", vendor.getId(), tier, billingCycle, saved.getRenewsAt());
        return saved;
    }

    @Transactional
    public VendorSubscription cancel(UUID vendorUserId) {
        VendorProfile vendor = vendorProfileService.getByUserId(vendorUserId);
        VendorSubscription subscription = getOrCreateForProfile(vendor);

        subscription.setTier(SubscriptionTier.FREE);
        subscription.setBillingCycle(null);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setRenewsAt(null);
        subscription.setCancelledAt(Instant.now());

        VendorSubscription saved = vendorSubscriptionRepository.save(subscription);
        log.info("Vendor {} cancelled their paid subscription, reverted to FREE", vendor.getId());
        return saved;
    }

    /** Reaper — see LeadExpiryReaperScheduler for the same pattern applied to leads. */
    @Transactional
    public int expireLapsedSubscriptions() {
        var expiredIds = vendorSubscriptionRepository.findExpiredActiveSubscriptionIds(Instant.now());
        int expired = 0;
        for (UUID id : expiredIds) {
            vendorSubscriptionRepository.findById(id).ifPresent(subscription -> {
                subscription.setStatus(SubscriptionStatus.EXPIRED);
                vendorSubscriptionRepository.save(subscription);
            });
            expired++;
        }
        if (expired > 0) {
            log.info("Expired {} lapsed vendor subscription(s)", expired);
        }
        return expired;
    }

    @Transactional(readOnly = true)
    public VendorSubscription getById(UUID subscriptionId) {
        return vendorSubscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> ResourceNotFoundException.of("VendorSubscription", subscriptionId));
    }

    private VendorSubscription getOrCreateForProfile(VendorProfile vendor) {
        return vendorSubscriptionRepository.findByVendorId(vendor.getId())
                .orElseGet(() -> {
                    VendorSubscription subscription = new VendorSubscription();
                    subscription.setVendor(vendor);
                    return vendorSubscriptionRepository.save(subscription);
                });
    }
}
