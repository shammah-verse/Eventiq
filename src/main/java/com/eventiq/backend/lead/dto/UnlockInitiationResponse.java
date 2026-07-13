package com.eventiq.backend.lead.dto;

import java.util.UUID;

public record UnlockInitiationResponse(
        UUID leadId,
        UUID paymentTransactionId,
        String checkoutRequestId,
        String message
) {
}
