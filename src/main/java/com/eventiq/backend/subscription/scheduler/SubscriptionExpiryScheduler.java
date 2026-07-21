package com.eventiq.backend.subscription.scheduler;

import com.eventiq.backend.subscription.service.SubscriptionService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Same pattern as lead/'s LeadExpiryReaperScheduler — see its Javadoc. */
@Component
@RequiredArgsConstructor
public class SubscriptionExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionExpiryScheduler.class);

    private final SubscriptionService subscriptionService;

    @Scheduled(fixedDelay = 3_600_000, initialDelay = 60_000)
    public void expireLapsedSubscriptions() {
        try {
            subscriptionService.expireLapsedSubscriptions();
        } catch (RuntimeException e) {
            log.error("Subscription expiry run failed", e);
        }
    }
}
