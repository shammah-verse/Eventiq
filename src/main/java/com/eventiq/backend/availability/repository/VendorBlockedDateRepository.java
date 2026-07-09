package com.eventiq.backend.availability.repository;

import com.eventiq.backend.availability.entity.VendorBlockedDate;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VendorBlockedDateRepository extends JpaRepository<VendorBlockedDate, UUID> {

    List<VendorBlockedDate> findByVendorIdOrderByBlockedDateAsc(UUID vendorId);

    Optional<VendorBlockedDate> findByVendorIdAndBlockedDate(UUID vendorId, LocalDate blockedDate);

    boolean existsByVendorIdAndBlockedDate(UUID vendorId, LocalDate blockedDate);
}
