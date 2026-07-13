package com.eventiq.backend.wallet.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record WalletTransactionResponse(
        UUID id,
        String type,
        BigDecimal amount,
        String referenceType,
        UUID referenceId,
        String description,
        Instant createdAt
) {
}
