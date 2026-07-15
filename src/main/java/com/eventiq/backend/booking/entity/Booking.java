package com.eventiq.backend.booking.entity;

import com.eventiq.backend.common.entity.BaseAuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Post-unlock booking confirmation (Section 2: "Post-unlock booking
 * confirmation (optional booking fee)"). One created automatically per
 * LeadUnlock (see LeadService.onPaymentSucceeded), starting
 * PENDING_CONFIRMATION — the vendor marks it CONFIRMED once the actual
 * booking with the host is finalized outside the platform (a phone call, a
 * signed contract, etc.), or CANCELLED if it falls through.
 *
 * Scoping note: {@code bookingFeeAmount} is recorded as a plain field, not
 * wired to an actual Daraja STK push collection flow in this iteration —
 * the spec doesn't specify the collection mechanics for this optional fee
 * (who initiates it, refund policy if the booking falls through
 * afterward, etc.), and guessing at that design would risk building the
 * wrong money-flow shape for a feature explicitly marked "optional".
 * Booking confirmation and fee *tracking* are real; fee *collection* is
 * deferred until that's specified.
 */
@Entity
@Table(name = "bookings")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "leadUnlockId", "status"})
public class Booking extends BaseAuditableEntity {

    @Column(name = "lead_unlock_id", nullable = false, unique = true)
    private UUID leadUnlockId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private BookingStatus status = BookingStatus.PENDING_CONFIRMATION;

    @Column(name = "booking_fee_amount", precision = 12, scale = 2)
    private BigDecimal bookingFeeAmount;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = 1000)
    private String cancellationReason;
}
