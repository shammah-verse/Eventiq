package com.eventiq.backend.audit.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditLogResponse(
        UUID id,
        UUID actorId,
        String action,
        String targetType,
        UUID targetId,
        Map<String, Object> beforeState,
        Map<String, Object> afterState,
        Instant createdAt
) {
}
