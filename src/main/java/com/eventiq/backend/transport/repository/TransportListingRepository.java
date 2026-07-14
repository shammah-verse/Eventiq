package com.eventiq.backend.transport.repository;

import com.eventiq.backend.transport.entity.TransportListing;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransportListingRepository extends JpaRepository<TransportListing, UUID> {

    List<TransportListing> findByVendorIdOrderByCreatedAtDesc(UUID vendorId);

    Optional<TransportListing> findByIdAndVendorId(UUID id, UUID vendorId);
}
