package com.eventiq.backend.commission.repository;

import com.eventiq.backend.commission.entity.CommissionRule;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CommissionRuleRepository extends JpaRepository<CommissionRule, UUID> {

    Optional<CommissionRule> findByEventTypeIdAndActiveTrue(UUID eventTypeId);

    @Modifying
    @Query("UPDATE CommissionRule c SET c.active = false WHERE c.eventType.id = :eventTypeId AND c.active = true")
    int deactivateActiveForEventType(@Param("eventTypeId") UUID eventTypeId);
}
