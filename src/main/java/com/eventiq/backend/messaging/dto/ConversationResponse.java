package com.eventiq.backend.messaging.dto;

import java.time.Instant;
import java.util.UUID;

public record ConversationResponse(
        UUID id,
        UUID leadId,
        UUID referrerId,
        UUID vendorUserId,
        Instant createdAt
) {
}
