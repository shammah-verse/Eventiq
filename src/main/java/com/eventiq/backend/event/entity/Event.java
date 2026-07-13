package com.eventiq.backend.event.entity;

import com.eventiq.backend.common.entity.BaseAuditableEntity;
import com.eventiq.backend.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * An event lead submitted by a referrer on behalf of a host. Host contact
 * fields ({@code hostPhone}, {@code hostEmail}) are stored in full here —
 * masking happens at the DTO/mapper layer (see EventMapper), never by
 * omitting data from the entity itself, per Section 6: "Null out phone,
 * WhatsApp, email ... at the DTO/mapper layer (never rely on frontend
 * hiding)."
 *
 * {@code servicesNeeded} uses the same native Postgres array mapping as
 * VendorProfile.categories — see that class's Javadoc for why.
 */
@Entity
@Table(name = "events")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "county", "status", "eventDate"})
public class Event extends BaseAuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "referrer_id", nullable = false)
    private User referrer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_type_id", nullable = false)
    private EventType eventType;

    @Column(name = "host_name", nullable = false)
    private String hostName;

    @Column(name = "host_phone", nullable = false, length = 32)
    private String hostPhone;

    @Column(name = "host_email")
    private String hostEmail;

    @Column(name = "county", nullable = false, length = 128)
    private String county;

    /** See VendorProfile's latitude/longitude Javadoc — same pattern here. */
    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "budget_min", precision = 12, scale = 2)
    private BigDecimal budgetMin;

    @Column(name = "budget_max", precision = 12, scale = 2)
    private BigDecimal budgetMax;

    @Column(name = "event_date", nullable = false)
    private LocalDate eventDate;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "services_needed", columnDefinition = "text[]", nullable = false)
    private String[] servicesNeeded = new String[0];

    @Column(name = "notes", columnDefinition = "text")
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private EventStatus status = EventStatus.OPEN;
}
