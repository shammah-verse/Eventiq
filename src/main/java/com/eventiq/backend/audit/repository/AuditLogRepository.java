package com.eventiq.backend.audit.repository;

import com.eventiq.backend.audit.entity.AuditLog;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    @Query("""
            SELECT a FROM AuditLog a
            WHERE (:targetType IS NULL OR a.targetType = :targetType)
              AND (:targetId IS NULL OR a.targetId = :targetId)
              AND (:cursorCreatedAt IS NULL
                   OR a.createdAt < :cursorCreatedAt
                   OR (a.createdAt = :cursorCreatedAt AND a.id < :cursorId))
            ORDER BY a.createdAt DESC, a.id DESC
            """)
    List<AuditLog> findWithCursor(
            @Param("targetType") String targetType,
            @Param("targetId") UUID targetId,
            @Param("cursorCreatedAt") Instant cursorCreatedAt,
            @Param("cursorId") UUID cursorId,
            org.springframework.data.domain.Pageable pageable);
}
