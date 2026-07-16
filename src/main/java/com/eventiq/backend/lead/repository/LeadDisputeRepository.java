package com.eventiq.backend.lead.repository;

import com.eventiq.backend.lead.entity.DisputeStatus;
import com.eventiq.backend.lead.entity.LeadDispute;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeadDisputeRepository extends JpaRepository<LeadDispute, UUID> {

    Optional<LeadDispute> findByLeadUnlockId(UUID leadUnlockId);

    List<LeadDispute> findByStatusOrderByCreatedAtAsc(DisputeStatus status);

    long countByVendorIdAndStatus(UUID vendorId, DisputeStatus status);

    /** Used to enforce Section 5.3's rolling-30-day free-refund cap. */
    @Query("""
            SELECT COUNT(d) FROM LeadDispute d
            WHERE d.vendor.id = :vendorId AND d.status = 'APPROVED' AND d.createdAt >= :since
            """)
    long countApprovedDisputesForVendorSince(@Param("vendorId") UUID vendorId, @Param("since") Instant since);
}
