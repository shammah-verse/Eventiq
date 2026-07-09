package com.eventiq.backend.commission.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CommissionRuleResponse(
        UUID id,
        UUID eventTypeId,
        BigDecimal unlockPrice,
        BigDecimal referrerShare,
        BigDecimal platformShare,
        Instant effectiveFrom,
        boolean active
) {
}
