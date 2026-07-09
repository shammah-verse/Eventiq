package com.eventiq.backend.event.entity;

import com.eventiq.backend.common.entity.BaseAuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Admin-configurable event category (e.g. "Wedding") with the default lead
 * unlock price for that category. {@code baseUnlockPrice} here is a live,
 * editable value; once commission/ (Phase 3) exists, individual leads
 * snapshot the price that applied *at creation time* into a CommissionRule
 * reference rather than reading this field live, so editing a price here
 * never retroactively changes what an already-open lead costs to unlock.
 */
@Entity
@Table(name = "event_types")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "name", "active"})
public class EventType extends BaseAuditableEntity {

    @Column(name = "name", nullable = false, unique = true, length = 128)
    private String name;

    @Column(name = "base_unlock_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal baseUnlockPrice;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
