package com.eventiq.backend.lead.repository;

import com.eventiq.backend.lead.entity.LeadUnlock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LeadUnlockRepository extends JpaRepository<LeadUnlock, UUID> {

    Optional<LeadUnlock> findByLeadId(UUID leadId);

    List<LeadUnlock> findByVendorIdOrderByUnlockedAtDesc(UUID vendorId);
}
