package com.eventiq.backend.review.dto;

import java.time.Instant;
import java.util.UUID;

public record ReviewResponse(
        UUID id,
        UUID reviewerId,
        UUID revieweeId,
        String context,
        int rating,
        String comment,
        boolean verified,
        Instant createdAt
) {
}
