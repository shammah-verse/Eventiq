package com.eventiq.backend.lead.entity;

import com.eventiq.backend.commission.entity.CommissionRule;
import com.eventiq.backend.event.entity.Event;
import com.eventiq.backend.vendor.entity.VendorProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;

/**
 * The unlockable marketplace object for an {@link Event}. One-to-one with
 * Event (a lead is created once, when the event is submitted — see
 * LeadService.createFromEvent) but modeled as its own entity/table rather
 * than fields bolted onto Event, because Lead carries a fundamentally
 * different concern (exclusivity locking, payment state) that event/
 * itself has no business knowing about.
 *
 * {@code commissionRule} is the pricing snapshot described in Section 5.2 —
 * always read from this FK when calculating the unlock/commission split,
 * never from whatever CommissionRule happens to be active *now* for the
 * event type. See CommissionRule's Javadoc for why that row is treated as
 * immutable once created.
 *
 * Concurrency control: this entity uses PESSIMISTIC locking (SELECT ... FOR
 * UPDATE via LeadRepository.findByIdForUpdate), not the {@code @Version}
 * optimistic-locking column also present here. Both are valid per Section
 * 5.1 ("Use an optimistic locking version column, or a SELECT ... FOR
 * UPDATE pessimistic lock"); pessimistic was chosen for the OPEN→PENDING_PAYMENT
 * transition specifically because it gives every losing vendor an
 * immediate, clean rejection rather than an optimistic-retry loop under
 * contention — see LeadLockService's Javadoc for the full reasoning. The
 * `@Version` column is kept anyway as a second, independent safety net: if
 * any future code path ever updates a Lead without going through the
 * locking service, a lost update still can't slip through silently.
 */
@Entity
@Table(name = "leads")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "status", "lockedVendorId"})
public class Lead {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false, unique = true)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "commission_rule_id", nullable = false)
    private CommissionRule commissionRule;

    @Column(name = "unlock_price_snapshot", nullable = false, precision = 12, scale = 2)
    private BigDecimal unlockPriceSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private LeadStatus status = LeadStatus.OPEN;

    /**
     * Denormalized vendor id (not a mapped @ManyToOne to VendorProfile) —
     * deliberately a raw UUID column. During the OPEN→PENDING_PAYMENT
     * transition this is written inside a tight pessimistic-lock window;
     * keeping it a plain column avoids pulling a lazy association fetch
     * (and its own potential flush/query) into that critical section.
     * Read via VendorProfileService.getById(lead.getLockedVendorId()) when
     * the full VendorProfile is actually needed.
     */
    @Column(name = "locked_vendor_id")
    private UUID lockedVendorId;

    @Column(name = "locked_at")
    private Instant lockedAt;

    @Column(name = "payment_lock_expires_at")
    private Instant paymentLockExpiresAt;

    @Column(name = "unlocked_at")
    private Instant unlockedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public boolean isOpen() {
        return status == LeadStatus.OPEN;
    }
}
