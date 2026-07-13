package com.eventiq.backend.lead.scheduler;

import com.eventiq.backend.lead.service.LeadService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the reaper described in Section 5.1: "If a PENDING_PAYMENT lock is
 * not confirmed by Daraja within a short window ... automatically revert
 * the lead to OPEN via a scheduled reaper job so it isn't stuck locked to a
 * vendor who abandoned checkout." Every path that can leave a lead stuck
 * PENDING_PAYMENT (an STK push the user cancels with no callback, a lost
 * webhook, a network partition) eventually gets caught here even if the
 * synchronous failure-handling paths in LeadService miss it.
 *
 * Fixed one-minute interval is deliberately simple for v1 — no distributed
 * lock coordinating multiple app instances. LeadLockService.releaseIfPending
 * is itself safe to call redundantly from two instances at once (it
 * re-checks status under a fresh pessimistic lock before acting), so
 * running this on every instance in a future multi-instance deployment is
 * still correct, just mildly redundant — not worth a distributed lock for
 * that.
 */
@Component
@RequiredArgsConstructor
public class LeadExpiryReaperScheduler {

    private static final Logger log = LoggerFactory.getLogger(LeadExpiryReaperScheduler.class);

    private final LeadService leadService;

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void reapExpiredPaymentLocks() {
        try {
            leadService.reapExpiredPaymentLocks();
        } catch (RuntimeException e) {
            // Never let one bad run kill future scheduled executions.
            log.error("Lead expiry reaper run failed", e);
        }
    }
}
