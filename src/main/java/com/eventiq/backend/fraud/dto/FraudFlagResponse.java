package com.eventiq.backend.fraud.dto;

import java.time.Instant;
import java.util.UUID;

public record FraudFlagResponse(
        UUID id,
        String targetType,
        UUID targetId,
        String ruleCode,
        int riskScore,
        String reason,
        boolean reviewed,
        Instant createdAt
) {
}
