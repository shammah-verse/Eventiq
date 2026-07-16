package com.eventiq.backend.wallet.repository;

import com.eventiq.backend.wallet.entity.WithdrawalRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WithdrawalRequestRepository extends JpaRepository<WithdrawalRequest, UUID> {

    List<WithdrawalRequest> findByWalletIdOrderByRequestedAtDesc(UUID walletId);

    Optional<WithdrawalRequest> findByIdAndWalletId(UUID id, UUID walletId);

    List<WithdrawalRequest> findByStatusOrderByRequestedAtAsc(com.eventiq.backend.wallet.entity.WithdrawalStatus status);

    long countByWalletIdAndStatus(UUID walletId, com.eventiq.backend.wallet.entity.WithdrawalStatus status);

    long countByWalletIdAndRequestedAtAfter(UUID walletId, java.time.Instant since);
}
