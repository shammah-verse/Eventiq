package com.eventiq.backend.event.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record EventTypeResponse(
        UUID id,
        String name,
        BigDecimal baseUnlockPrice
) {
}
