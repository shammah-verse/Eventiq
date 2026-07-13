package com.eventiq.backend.availability.repository;

import com.eventiq.backend.availability.entity.VendorAvailability;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VendorAvailabilityRepository extends JpaRepository<VendorAvailability, UUID> {

    Optional<VendorAvailability> findByVendorId(UUID vendorId);
}
