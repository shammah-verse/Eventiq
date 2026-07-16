package com.eventiq.backend.admin.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record EventTypeResponse(
        UUID id,
        String name,
        BigDecimal baseUnlockPrice,
        boolean active
) {
}
