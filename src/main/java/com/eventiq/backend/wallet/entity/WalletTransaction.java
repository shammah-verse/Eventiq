package com.eventiq.backend.wallet.entity;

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
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * An immutable ledger entry. Once written, a WalletTransaction is never
 * updated or deleted — reversing a credit means writing a new
 * {@code REFUND_REVERSAL} row referencing the same {@code referenceId}, not
 * editing the original CREDIT row, so the full history is always
 * reconstructable from the ledger alone.
 *
 * {@code (referenceType, referenceId, type)} is unique at the database
 * level (see V3 migration) — this is the idempotency backstop described in
 * WalletService: attempting to write the same logical transaction twice
 * (e.g. a retried Daraja callback re-triggering a lead-unlock credit) fails
 * the insert instead of double-crediting the wallet.
 */
@Entity
@Table(name = "wallet_transactions")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "type", "amount", "referenceType", "referenceId"})
public class WalletTransaction {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id", nullable = false)
    private Wallet wallet;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16)
    private WalletTransactionType type;

    @Column(name = "amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "reference_type", nullable = false, length = 64)
    private String referenceType;

    @Column(name = "reference_id", nullable = false)
    private UUID referenceId;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
