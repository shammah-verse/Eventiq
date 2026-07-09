package com.eventiq.backend.wallet.dto;

import jakarta.validation.constraints.Size;

public record WithdrawalDecisionRequest(

        @Size(max = 1000)
        String reason
) {
}
