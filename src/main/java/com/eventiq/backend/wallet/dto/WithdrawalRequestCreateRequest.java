package com.eventiq.backend.wallet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

public record WithdrawalRequestCreateRequest(

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "1", message = "Minimum withdrawal amount is 1")
        BigDecimal amount,

        @NotBlank(message = "Phone number is required for M-Pesa payout")
        @Pattern(regexp = "^\\+?[0-9]{7,15}$", message = "Phone must be 7-15 digits, optionally prefixed with +")
        String phoneNumber
) {
}
