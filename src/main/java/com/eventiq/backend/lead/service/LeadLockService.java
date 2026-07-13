package com.eventiq.backend.lead.service;

import com.eventiq.backend.common.exception.ConflictException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.config.LeadProperties;
import com.eventiq.backend.lead.entity.Lead;
import com.eventiq.backend.lead.entity.LeadStatus;
import com.eventiq.backend.lead.repository.LeadRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Isolated on purpose: every method here is short, {@code @Transactional},
 * and touches nothing outside the {@code leads} table. This class exists as
 * a separate Spring bean (not folded into {@code LeadService}) specifically
 * so that {@code LeadService.initiateUnlock} — which needs to call Daraja
 * (a slow external HTTP call) *between* acquiring the lock and potentially
 * reverting it — calls these methods as genuine external bean invocations
 * that go through Spring's transactional proxy, each opening and
 * committing its own short transaction. If this logic were instead defined
 * as private/self-invoked methods on LeadService, Spring's proxy-based
 * {@code @Transactional} would silently NOT apply to those internal calls
 * (the classic Spring AOP self-invocation gap), and the pessimistic lock
 * would stay held for the entire duration of the Daraja call — exactly the
 * bug Section 5.1 warns against ("never let two vendors both get sent to
 * payment for the same lead" requires the lock to be released the instant
 * the OPEN→PENDING_PAYMENT transition commits, not held through the
 * network round-trip).
 */
@Service
@RequiredArgsConstructor
public class LeadLockService {

    private static final Logger log = LoggerFactory.getLogger(LeadLockService.class);

    private final LeadRepository leadRepository;
    private final LeadProperties leadProperties;

    /**
     * The exclusivity check-and-transition itself. Acquires a
     * {@code SELECT ... FOR UPDATE} lock, checks status is OPEN, and if so
     * atomically transitions to PENDING_PAYMENT — all within one short
     * transaction that commits (releasing the lock) before this method
     * returns. Any concurrent caller blocked on the row lock then sees the
     * new PENDING_PAYMENT status the instant it acquires the lock next, and
     * rejects immediately per Section 5.1 — it never reaches this far
     * without first losing the race cleanly.
     */
    @Transactional
    public Lead lockForPayment(UUID leadId, UUID vendorProfileId) {
        Lead lead = leadRepository.findByIdForUpdate(leadId)
                .orElseThrow(() -> ResourceNotFoundException.of("Lead", leadId));

        if (lead.getStatus() != LeadStatus.OPEN) {
            throw new ConflictException("LEAD_ALREADY_LOCKED",
                    "This lead is no longer available (status: " + lead.getStatus() + ")");
        }

        Instant now = Instant.now();
        lead.setStatus(LeadStatus.PENDING_PAYMENT);
        lead.setLockedVendorId(vendorProfileId);
        lead.setLockedAt(now);
        lead.setPaymentLockExpiresAt(now.plus(leadProperties.getPaymentLockTtlMinutes(), ChronoUnit.MINUTES));

        Lead saved = leadRepository.save(lead);
        log.info("Lead {} locked to vendor {} until {}", leadId, vendorProfileId, saved.getPaymentLockExpiresAt());
        return saved;
    }

    /**
     * Reverts a PENDING_PAYMENT lock back to OPEN — used both when payment
     * initiation fails outright (called synchronously right after
     * {@link #lockForPayment}) and by the reaper job for locks that timed
     * out waiting on a Daraja callback that never arrived.
     *
     * Defensive by design: only reverts if the lead is still
     * PENDING_PAYMENT and still locked to the expected vendor. If the lead
     * has already moved on (e.g. a payment success callback landed between
     * this being scheduled and actually running), this is a safe no-op
     * rather than an incorrect overwrite of a newer state.
     */
    @Transactional
    public boolean releaseLockIfMatches(UUID leadId, UUID expectedVendorId) {
        Lead lead = leadRepository.findByIdForUpdate(leadId)
                .orElseThrow(() -> ResourceNotFoundException.of("Lead", leadId));

        boolean stillMatchesExpectedLock = lead.getStatus() == LeadStatus.PENDING_PAYMENT
                && expectedVendorId.equals(lead.getLockedVendorId());
        if (!stillMatchesExpectedLock) {
            log.info("Skipping lock release for lead {} — state has already moved on (status={})", leadId, lead.getStatus());
            return false;
        }

        lead.setStatus(LeadStatus.OPEN);
        lead.setLockedVendorId(null);
        lead.setLockedAt(null);
        lead.setPaymentLockExpiresAt(null);
        leadRepository.save(lead);
        log.info("Released expired/failed payment lock on lead {} (was vendor {})", leadId, expectedVendorId);
        return true;
    }

    /**
     * Same defensive revert as {@link #releaseLockIfMatches}, but without
     * requiring the caller to already know which vendor holds the lock —
     * used by the reaper job (Section 5.1's TTL-expiry sweep) and by
     * {@code LeadService.onPaymentFailed}, where the correlation is already
     * established via the leadId itself (a Daraja checkoutRequestId is
     * tied 1:1 to a single {@code initiateUnlock} attempt, so "this
     * checkoutRequestId's payment failed" is sufficient grounds to release
     * whatever lock that attempt created, without needing to separately
     * thread the vendor id through the payment-event chain).
     */
    @Transactional
    public boolean releaseIfPending(UUID leadId) {
        Lead lead = leadRepository.findByIdForUpdate(leadId)
                .orElseThrow(() -> ResourceNotFoundException.of("Lead", leadId));

        if (lead.getStatus() != LeadStatus.PENDING_PAYMENT) {
            log.info("Skipping lock release for lead {} — status is already {}", leadId, lead.getStatus());
            return false;
        }

        UUID previouslyLockedVendorId = lead.getLockedVendorId();
        lead.setStatus(LeadStatus.OPEN);
        lead.setLockedVendorId(null);
        lead.setLockedAt(null);
        lead.setPaymentLockExpiresAt(null);
        leadRepository.save(lead);
        log.info("Released payment lock on lead {} (was vendor {})", leadId, previouslyLockedVendorId);
        return true;
    }
}
