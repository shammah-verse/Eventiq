package com.eventiq.backend.subscription.entity;

import com.eventiq.backend.common.entity.BaseAuditableEntity;
import com.eventiq.backend.vendor.entity.VendorProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * A vendor's subscription tier. One row per vendor, always representing
 * their current state — {@code tier} is not reset destructively when a
 * paid period lapses; instead {@code status} flips to EXPIRED and callers
 * that need to know "does this vendor currently get premium benefits"
 * check both together (see SubscriptionService.getEffectiveTier), so the
 * record still shows what they were on historically without a separate
 * history table.
 *
 * Scoping note: no recurring billing collection is wired to this — M-Pesa
 * (Daraja) has no native recurring-charge primitive equivalent to card
 * subscriptions, and building a manual reminder-based recurring flow was
 * out of scope for this pass. {@code subscribe()} changes the tier
 * immediately (an admin/vendor-initiated state change); actually charging
 * for it is a future integration, same scoping stance as booking/'s
 * optional fee.
 */
@Entity
@Table(name = "vendor_subscriptions")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "tier", "status"})
public class VendorSubscription extends BaseAuditableEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false, unique = true)
    private VendorProfile vendor;

    @Enumerated(EnumType.STRING)
    @Column(name = "tier", nullable = false, length = 24)
    private SubscriptionTier tier = SubscriptionTier.FREE;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_cycle", length = 16)
    private BillingCycle billingCycle;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private SubscriptionStatus status = SubscriptionStatus.ACTIVE;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "renews_at")
    private Instant renewsAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    /** Effective tier accounting for expiry — FREE if the paid period has lapsed, regardless of the stored tier. */
    public SubscriptionTier effectiveTier() {
        return status == SubscriptionStatus.ACTIVE ? tier : SubscriptionTier.FREE;
    }
}
