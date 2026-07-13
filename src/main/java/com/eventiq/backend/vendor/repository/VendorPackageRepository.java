package com.eventiq.backend.vendor.repository;

import com.eventiq.backend.vendor.entity.VendorPackage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VendorPackageRepository extends JpaRepository<VendorPackage, UUID> {

    List<VendorPackage> findByVendorIdOrderByCreatedAtDesc(UUID vendorId);

    Optional<VendorPackage> findByIdAndVendorId(UUID id, UUID vendorId);
}
