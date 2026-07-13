package com.eventiq.backend.commission.entity;

import com.eventiq.backend.event.entity.EventType;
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
 * A commission split for an event type, active for some window of time.
 * Rows are treated as immutable once created — "versioned" per Section 4
 * means creating a new row and deactivating the old one, never UPDATE-ing
 * unlockPrice/referrerShare/platformShare on an existing row. This matters
 * because {@link com.eventiq.backend.lead.entity.Lead} stores a direct FK
 * to the specific CommissionRule that applied when it was created
 * (Section 5.2: "do NOT recompute from current rules — use the rate that
 * applied when the lead was created"). If rows were mutable, editing a
 * price here would retroactively change payouts for leads already open
 * under it — exactly what that section says not to do.
 */
@Entity
@Table(name = "commission_rules")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "unlockPrice", "active"})
public class CommissionRule {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_type_id", nullable = false)
    private EventType eventType;

    @Column(name = "unlock_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unlockPrice;

    @Column(name = "referrer_share", nullable = false, precision = 12, scale = 2)
    private BigDecimal referrerShare;

    @Column(name = "platform_share", nullable = false, precision = 12, scale = 2)
    private BigDecimal platformShare;

    @Column(name = "effective_from", nullable = false)
    private Instant effectiveFrom = Instant.now();

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
