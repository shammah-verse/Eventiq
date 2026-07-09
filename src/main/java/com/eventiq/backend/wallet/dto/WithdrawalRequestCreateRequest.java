package com.eventiq.backend.wallet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record WithdrawalRequestCreateRequest(

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "1", message = "Minimum withdrawal amount is 1")
        BigDecimal amount
) {
}
