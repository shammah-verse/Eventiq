package com.eventiq.backend.lead.entity;

import com.eventiq.backend.payment.entity.PaymentTransaction;
import com.eventiq.backend.vendor.entity.VendorProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * The permanent transaction record of a lead unlock — written exactly once
 * per lead (enforced by the unique constraint on lead_id) at the moment
 * {@link LeadStatus#UNLOCKED} is reached. This row, not the Lead's
 * lockedVendorId field, is the authoritative answer to "who unlocked this
 * lead" going forward — lockedVendorId only means something during the
 * transient PENDING_PAYMENT window.
 */
@Entity
@Table(name = "lead_unlocks")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "leadId"})
public class LeadUnlock {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "lead_id", nullable = false, unique = true)
    private UUID leadId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false)
    private VendorProfile vendor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_transaction_id", nullable = false)
    private PaymentTransaction paymentTransaction;

    @Column(name = "paid_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal paidAmount;

    @Column(name = "unlocked_at", nullable = false)
    private Instant unlockedAt = Instant.now();
}
