package com.eventiq.backend.wallet.repository;

import com.eventiq.backend.wallet.entity.Wallet;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletRepository extends JpaRepository<Wallet, UUID> {

    Optional<Wallet> findByUserId(UUID userId);

    /**
     * Pessimistic write lock on the wallet row, held for the duration of
     * the enclosing transaction. Every balance mutation in WalletService
     * goes through this — see that class's Javadoc for why a lock (rather
     * than optimistic retry) is the right tool for a value that many
     * different flows (unlock credits, refund reversals, withdrawals) can
     * all try to touch concurrently for the same wallet.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.user.id = :userId")
    Optional<Wallet> findByUserIdForUpdate(@Param("userId") UUID userId);

    @Query("SELECT COALESCE(SUM(w.balance), 0) FROM Wallet w")
    java.math.BigDecimal sumAllBalances();
}
