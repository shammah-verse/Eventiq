package com.eventiq.backend.wallet.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record WithdrawalResponse(
        UUID id,
        BigDecimal amount,
        String status,
        String method,
        Instant requestedAt,
        Instant processedAt,
        String failureReason
) {
}
