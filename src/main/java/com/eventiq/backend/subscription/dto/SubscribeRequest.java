package com.eventiq.backend.subscription.dto;

import com.eventiq.backend.subscription.entity.BillingCycle;
import com.eventiq.backend.subscription.entity.SubscriptionTier;
import jakarta.validation.constraints.NotNull;

public record SubscribeRequest(

        @NotNull(message = "tier is required")
        SubscriptionTier tier,

        @NotNull(message = "billingCycle is required")
        BillingCycle billingCycle
) {
}
