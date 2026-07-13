package com.eventiq.backend.vendor.entity;

import com.eventiq.backend.common.entity.BaseAuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * A single bookable offering under a vendor's profile — a price-ranged
 * package or service line item.
 *
 * Naming note: the spec's Section 4 lists this as two separate concepts,
 * "VendorService / VendorPackage". They're merged into one entity here
 * because in practice a "service" (e.g. "wedding photography") and a
 * "package" (e.g. "Silver package — 4hrs, 200 edited photos") are the same
 * shape of data (name, description, price range) and splitting them would
 * mean two nearly-identical tables with no behavioral difference. Naming it
 * {@code VendorPackage} rather than {@code VendorService} also avoids a
 * naming collision with this codebase's {@code XxxService} application-layer
 * convention (a class literally named VendorService sitting next to
 * VendorProfileService would be confusing about which one is the domain
 * entity and which is the Spring service bean).
 */
@Entity
@Table(name = "vendor_packages")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "name", "active"})
public class VendorPackage extends BaseAuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false)
    private VendorProfile vendor;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "price_min", precision = 12, scale = 2)
    private BigDecimal priceMin;

    @Column(name = "price_max", precision = 12, scale = 2)
    private BigDecimal priceMax;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
