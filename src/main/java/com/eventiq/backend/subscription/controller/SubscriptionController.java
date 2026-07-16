package com.eventiq.backend.subscription.controller;

import com.eventiq.backend.subscription.dto.SubscribeRequest;
import com.eventiq.backend.subscription.dto.SubscriptionResponse;
import com.eventiq.backend.subscription.entity.VendorSubscription;
import com.eventiq.backend.subscription.service.SubscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/vendors/me/subscription")
@RequiredArgsConstructor
@PreAuthorize("hasRole('VENDOR')")
@Tag(name = "Subscriptions", description = "Vendor premium tier self-service")
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    @GetMapping
    @Operation(summary = "Get the current vendor's subscription")
    public ResponseEntity<SubscriptionResponse> getOwn(Authentication authentication) {
        return ResponseEntity.ok(toResponse(subscriptionService.getOrCreateForVendorUser(userId(authentication))));
    }

    @PatchMapping
    @Operation(summary = "Subscribe to a paid tier (billing collection not yet wired — see README)")
    public ResponseEntity<SubscriptionResponse> subscribe(
            @Valid @RequestBody SubscribeRequest request, Authentication authentication) {
        var subscription = subscriptionService.subscribe(userId(authentication), request.tier(), request.billingCycle());
        return ResponseEntity.ok(toResponse(subscription));
    }

    @PatchMapping("/cancel")
    @Operation(summary = "Cancel a paid subscription, reverting to FREE")
    public ResponseEntity<SubscriptionResponse> cancel(Authentication authentication) {
        return ResponseEntity.ok(toResponse(subscriptionService.cancel(userId(authentication))));
    }

    private SubscriptionResponse toResponse(VendorSubscription subscription) {
        return new SubscriptionResponse(
                subscription.getId(), subscription.getTier().name(), subscription.effectiveTier().name(),
                subscription.getBillingCycle() != null ? subscription.getBillingCycle().name() : null,
                subscription.getStatus().name(), subscription.getStartedAt(), subscription.getRenewsAt());
    }

    private UUID userId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
