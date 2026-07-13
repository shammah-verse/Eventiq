package com.eventiq.backend.commission.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record CommissionRuleRequest(

        @NotNull(message = "eventTypeId is required")
        UUID eventTypeId,

        @NotNull(message = "referrerShare is required")
        @DecimalMin(value = "0", message = "referrerShare cannot be negative")
        BigDecimal referrerShare,

        @NotNull(message = "platformShare is required")
        @DecimalMin(value = "0", message = "platformShare cannot be negative")
        BigDecimal platformShare
) {
}
