package com.eventiq.backend.lead.entity;

import com.eventiq.backend.user.entity.User;
import com.eventiq.backend.vendor.entity.VendorProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * A vendor's refund request against a specific {@link LeadUnlock}, per
 * Section 5.3. Resolution policy: on approval, the refund is credited back
 * to the vendor's wallet as platform-absorbed loss — the referrer's
 * original commission credit is never clawed back (Section 5.3: "recommend
 * the platform absorbs the loss from its own share rather than clawing
 * back the referrer's, since clawing back the referrer punishes someone
 * who didn't do anything wrong"). Approving a dispute never reopens the
 * underlying lead to other vendors (Section 5.1).
 */
@Entity
@Table(name = "lead_disputes")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "reasonCode", "status"})
public class LeadDispute {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "lead_unlock_id", nullable = false, unique = true)
    private UUID leadUnlockId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false)
    private VendorProfile vendor;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_code", nullable = false, length = 64)
    private DisputeReasonCode reasonCode;

    @Column(name = "evidence_notes", columnDefinition = "text")
    private String evidenceNotes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private DisputeStatus status = DisputeStatus.PENDING;

    @Column(name = "resolution_note", length = 1000)
    private String resolutionNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by")
    private User resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
