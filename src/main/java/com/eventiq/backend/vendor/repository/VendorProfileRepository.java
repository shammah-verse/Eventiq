package com.eventiq.backend.vendor.repository;

import com.eventiq.backend.vendor.entity.VendorProfile;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VendorProfileRepository extends JpaRepository<VendorProfile, UUID>, JpaSpecificationExecutor<VendorProfile> {

    Optional<VendorProfile> findByUserId(UUID userId);

    boolean existsByUserId(UUID userId);

    long countByVerificationStatus(com.eventiq.backend.vendor.entity.VerificationStatus status);

    /**
     * Locked read for the rating-average update in
     * VendorProfileService.recordRating — concurrent reviews landing at the
     * same moment must not race on the read-modify-write of
     * ratingAvg/ratingCount, the same class of bug WalletService's
     * pessimistic locking exists to prevent for balances.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM VendorProfile v WHERE v.id = :id")
    Optional<VendorProfile> findByIdForUpdate(@Param("id") UUID id);
}
