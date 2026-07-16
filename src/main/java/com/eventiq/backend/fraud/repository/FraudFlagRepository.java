package com.eventiq.backend.fraud.repository;

import com.eventiq.backend.fraud.entity.FraudFlag;
import com.eventiq.backend.fraud.entity.FraudTargetType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FraudFlagRepository extends JpaRepository<FraudFlag, UUID> {

    List<FraudFlag> findByReviewedFalseOrderByCreatedAtAsc();

    List<FraudFlag> findByTargetTypeAndTargetIdOrderByCreatedAtDesc(FraudTargetType targetType, UUID targetId);

    @Query("SELECT COUNT(f) FROM FraudFlag f WHERE f.targetType = :targetType AND f.targetId = :targetId AND f.createdAt >= :since")
    long countByTargetSince(@Param("targetType") FraudTargetType targetType, @Param("targetId") UUID targetId, @Param("since") Instant since);
}
