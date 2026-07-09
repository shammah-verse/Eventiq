package com.eventiq.backend.lead.repository;

import com.eventiq.backend.lead.entity.Lead;
import com.eventiq.backend.lead.entity.LeadStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeadRepository extends JpaRepository<Lead, UUID> {

    Optional<Lead> findByEventId(UUID eventId);

    /**
     * The exclusivity lock itself — see Lead's and LeadLockService's
     * Javadoc. Every vendor racing to unlock the same lead calls this;
     * exactly one gets the row lock first, transitions the status, and
     * commits (releasing the lock) before any other waiting transaction
     * proceeds to see the now-non-OPEN status and reject cleanly.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Lead l WHERE l.id = :id")
    Optional<Lead> findByIdForUpdate(@Param("id") UUID id);

    /** Used by the reaper job — a plain (non-locking) scan is fine here since each stuck row is then locked individually before being reverted. */
    @Query("SELECT l.id FROM Lead l WHERE l.status = 'PENDING_PAYMENT' AND l.paymentLockExpiresAt < :now")
    List<UUID> findExpiredPendingPaymentLeadIds(@Param("now") Instant now);
}
