package com.eventiq.backend.availability.entity;

import com.eventiq.backend.common.entity.BaseAuditableEntity;
import com.eventiq.backend.vendor.entity.VendorProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.util.LinkedHashMap;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A vendor's booking-side availability settings. One-to-one with
 * VendorProfile.
 *
 * {@code workingHours} is stored as native Postgres {@code jsonb} via
 * Hibernate 6's {@code @JdbcTypeCode(SqlTypes.JSON)} (backed by Jackson,
 * already on the classpath via spring-boot-starter-web — no extra
 * dependency needed). Keys are three-letter day codes (MON..SUN), values
 * are either a "HH:mm-HH:mm" range or the literal "CLOSED". Kept as a plain
 * Map rather than a typed record for this phase — the frontend owns the
 * exact shape it needs, and this avoids a migration every time that shape
 * changes.
 */
@Entity
@Table(name = "vendor_availability")
@Getter
@Setter
@NoArgsConstructor
public class VendorAvailability extends BaseAuditableEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false, unique = true)
    private VendorProfile vendor;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "working_hours", columnDefinition = "jsonb", nullable = false)
    private Map<String, String> workingHours = new LinkedHashMap<>();

    @Column(name = "max_daily_bookings", nullable = false)
    private int maxDailyBookings = 1;

    @Column(name = "auto_accept", nullable = false)
    private boolean autoAccept = false;
}
