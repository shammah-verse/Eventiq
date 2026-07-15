package com.eventiq.backend.transport.entity;

import com.eventiq.backend.common.entity.BaseAuditableEntity;
import com.eventiq.backend.vendor.entity.VendorProfile;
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
 * A transport vendor's bookable vehicle offering — the TRANSPORT-category
 * specialization of VendorPackage. Kept as its own entity rather than
 * reusing VendorPackage because transport pricing has a genuinely different
 * shape (capacity, per-km rates) that would otherwise mean bolting
 * transport-only nullable columns onto the generic package table.
 */
@Entity
@Table(name = "transport_listings")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "vehicleType", "capacity"})
public class TransportListing extends BaseAuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false)
    private VendorProfile vendor;

    @Column(name = "vehicle_type", nullable = false, length = 64)
    private String vehicleType;

    @Column(name = "capacity", nullable = false)
    private int capacity;

    @Column(name = "flat_rate", precision = 12, scale = 2)
    private BigDecimal flatRate;

    @Column(name = "rate_per_km", precision = 12, scale = 2)
    private BigDecimal ratePerKm;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
