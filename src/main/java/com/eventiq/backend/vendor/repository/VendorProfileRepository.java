package com.eventiq.backend.vendor.repository;

import com.eventiq.backend.vendor.entity.VendorProfile;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface VendorProfileRepository extends JpaRepository<VendorProfile, UUID>, JpaSpecificationExecutor<VendorProfile> {

    Optional<VendorProfile> findByUserId(UUID userId);

    boolean existsByUserId(UUID userId);
}
