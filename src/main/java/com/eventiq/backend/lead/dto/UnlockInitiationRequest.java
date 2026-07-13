package com.eventiq.backend.lead.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UnlockInitiationRequest(

        @NotBlank(message = "Phone number is required for M-Pesa payment")
        @Pattern(regexp = "^\\+?[0-9]{7,15}$", message = "Phone must be 7-15 digits, optionally prefixed with +")
        String phoneNumber
) {
}
