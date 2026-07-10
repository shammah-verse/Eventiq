package com.eventiq.backend.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Tracks one Daraja STK Push or B2C attempt end to end. {@code checkoutRequestId}
 * is unique at the database level and is the primary idempotency key this
 * class's callers check before processing a callback (Section 5.4:
 * "Idempotency is mandatory on all payment callback endpoints — Daraja can
 * retry webhooks"). {@code darajaReceiptNumber} is a second, independent
 * unique constraint — belt-and-braces against the (unlikely but
 * not-impossible) case of two different checkout requests somehow both
 * claiming the same M-Pesa receipt.
 */
@Entity
@Table(name = "payment_transactions")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "purpose", "status", "checkoutRequestId"})
public class PaymentTransaction {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "checkout_request_id", nullable = false, unique = true, length = 64)
    private String checkoutRequestId;

    @Column(name = "merchant_request_id", length = 64)
    private String merchantRequestId;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 32)
    private PaymentPurpose purpose;

    /** The Lead id (LEAD_UNLOCK) or WithdrawalRequest id (WITHDRAWAL) this payment is for. */
    @Column(name = "reference_id", nullable = false)
    private UUID referenceId;

    @Column(name = "amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "phone_number", nullable = false, length = 32)
    private String phoneNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private PaymentStatus status = PaymentStatus.PENDING;

    @Column(name = "daraja_receipt_number", length = 64)
    private String darajaReceiptNumber;

    /**
     * The full raw callback payload, stored verbatim as text for audit
     * purposes. Deliberately NOT mapped with Hibernate's
     * {@code @JdbcTypeCode(SqlTypes.JSON)} — that mapping is meant for
     * serializing a POJO/Map to JSON, and applying it to a field that's
     * already a JSON-formatted String risks double-encoding it (wrapping
     * the JSON in an extra layer of string-escaping). This column is never
     * queried with JSON operators, only read back as-is for debugging, so
     * plain text is both simpler and safer here.
     */
    @Column(name = "raw_callback", columnDefinition = "text")
    private String rawCallback;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public boolean isTerminal() {
        return status == PaymentStatus.SUCCESS || status == PaymentStatus.FAILED || status == PaymentStatus.CANCELLED;
    }
}
