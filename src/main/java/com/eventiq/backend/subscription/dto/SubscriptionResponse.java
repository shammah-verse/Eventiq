package com.eventiq.backend.subscription.dto;

import java.time.Instant;
import java.util.UUID;

public record SubscriptionResponse(
        UUID id,
        String tier,
        String effectiveTier,
        String billingCycle,
        String status,
        Instant startedAt,
        Instant renewsAt
) {
}
