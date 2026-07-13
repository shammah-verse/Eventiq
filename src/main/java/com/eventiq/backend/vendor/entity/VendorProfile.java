package com.eventiq.backend.vendor.entity;

import com.eventiq.backend.common.entity.BaseAuditableEntity;
import com.eventiq.backend.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * A vendor's public marketplace profile. One-to-one with {@link User} — a
 * user needs the VENDOR role (checked at the service layer, not enforced by
 * this entity) before a profile can be created for them.
 *
 * {@code categories} is a native Postgres {@code text[]} (Hibernate 6's
 * built-in array mapping via {@code @JdbcTypeCode(SqlTypes.ARRAY)}, no extra
 * library needed) rather than a join table — see VendorCategory's Javadoc
 * for why. Stored as raw strings and converted to/from
 * {@link VendorCategory} at the mapper layer so an unrecognized legacy value
 * in the DB doesn't hard-fail entity loading.
 */
@Entity
@Table(name = "vendor_profiles")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "businessName", "verificationStatus"})
public class VendorProfile extends BaseAuditableEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "business_name", nullable = false)
    private String businessName;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "categories", columnDefinition = "text[]", nullable = false)
    private String[] categories = new String[0];

    @Column(name = "bio", columnDefinition = "text")
    private String bio;

    @Column(name = "county")
    private String county;

    /**
     * Precise coordinates for radius-based matching (matching/, Phase 3).
     * Nullable — a vendor with only a county set can still operate, just
     * without appearing in distance-ranked results. The database derives a
     * {@code geog geography(Point,4326)} column from these two via a
     * PostgreSQL GENERATED ALWAYS AS ... STORED expression (see V3
     * migration); that column is intentionally not mapped here at all —
     * every spatial query reads it through native SQL in matching/, so
     * Hibernate never needs to understand PostGIS geometry types.
     */
    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "service_area_radius_km")
    private Integer serviceAreaRadiusKm;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 32)
    private VerificationStatus verificationStatus = VerificationStatus.PENDING;

    @Column(name = "response_time_avg_minutes")
    private Integer responseTimeAvgMinutes;

    @Column(name = "rating_avg", precision = 3, scale = 2)
    private BigDecimal ratingAvg;

    @Column(name = "rating_count", nullable = false)
    private int ratingCount = 0;

    public boolean isVerified() {
        return verificationStatus == VerificationStatus.VERIFIED;
    }
}
