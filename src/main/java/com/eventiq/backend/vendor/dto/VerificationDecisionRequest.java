package com.eventiq.backend.vendor.dto;

import com.eventiq.backend.vendor.entity.VerificationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VerificationDecisionRequest(

        @NotNull(message = "Decision is required")
        VerificationStatus decision,

        @Size(max = 1000)
        String reason
) {
}
