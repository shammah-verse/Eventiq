package com.eventiq.backend.wallet.repository;

import com.eventiq.backend.wallet.entity.WalletTransaction;
import com.eventiq.backend.wallet.entity.WalletTransactionType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, UUID> {

    /**
     * Backed by the DB-level unique index on (referenceType, referenceId,
     * type) — see V3 migration. This is the query WalletService uses,
     * while already holding the wallet's row lock, to make credit/debit
     * idempotent under retried callbacks.
     */
    Optional<WalletTransaction> findByReferenceTypeAndReferenceIdAndType(
            String referenceType, UUID referenceId, WalletTransactionType type);

    @Query("""
            SELECT t FROM WalletTransaction t
            WHERE t.wallet.id = :walletId
              AND (:cursorCreatedAt IS NULL
                   OR t.createdAt < :cursorCreatedAt
                   OR (t.createdAt = :cursorCreatedAt AND t.id < :cursorId))
            ORDER BY t.createdAt DESC, t.id DESC
            """)
    List<WalletTransaction> findByWalletIdWithCursor(
            @Param("walletId") UUID walletId,
            @Param("cursorCreatedAt") Instant cursorCreatedAt,
            @Param("cursorId") UUID cursorId,
            org.springframework.data.domain.Pageable pageable);
}
