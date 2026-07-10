package com.eventiq.backend.lead.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LeadResponse(
        UUID id,
        UUID eventId,
        String status,
        BigDecimal unlockPriceSnapshot,
        Instant paymentLockExpiresAt,
        Instant unlockedAt
) {
}
