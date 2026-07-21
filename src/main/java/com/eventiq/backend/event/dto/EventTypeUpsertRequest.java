package com.eventiq.backend.event.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record EventTypeUpsertRequest(

        @NotBlank(message = "Name is required")
        @Size(max = 128)
        String name,

        @NotNull(message = "baseUnlockPrice is required")
        @DecimalMin(value = "0", message = "baseUnlockPrice cannot be negative")
        BigDecimal baseUnlockPrice
) {
}
