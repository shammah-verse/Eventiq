package com.eventiq.backend.subscription.repository;

import com.eventiq.backend.subscription.entity.VendorSubscription;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VendorSubscriptionRepository extends JpaRepository<VendorSubscription, UUID> {

    Optional<VendorSubscription> findByVendorId(UUID vendorId);

    @Query("SELECT s.id FROM VendorSubscription s WHERE s.status = 'ACTIVE' AND s.renewsAt IS NOT NULL AND s.renewsAt < :now")
    List<UUID> findExpiredActiveSubscriptionIds(@Param("now") Instant now);
}
