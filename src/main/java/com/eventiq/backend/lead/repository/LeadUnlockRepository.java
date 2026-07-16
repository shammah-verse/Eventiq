package com.eventiq.backend.lead.repository;

import com.eventiq.backend.lead.entity.LeadUnlock;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeadUnlockRepository extends JpaRepository<LeadUnlock, UUID> {

    Optional<LeadUnlock> findByLeadId(UUID leadId);

    List<LeadUnlock> findByVendorIdOrderByUnlockedAtDesc(UUID vendorId);

    long countByVendorId(UUID vendorId);

    @Query("SELECT COALESCE(SUM(u.paidAmount), 0) FROM LeadUnlock u")
    BigDecimal sumPaidAmountPlatformWide();

    @Query("SELECT COALESCE(SUM(u.paidAmount), 0) FROM LeadUnlock u WHERE u.vendor.id = :vendorId")
    BigDecimal sumPaidAmountForVendor(@Param("vendorId") UUID vendorId);
}
