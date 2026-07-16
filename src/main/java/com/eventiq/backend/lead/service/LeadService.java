package com.eventiq.backend.lead.service;

import com.eventiq.backend.commission.entity.CommissionRule;
import com.eventiq.backend.commission.service.CommissionRuleService;
import com.eventiq.backend.common.exception.BadRequestException;
import com.eventiq.backend.common.exception.ConflictException;
import com.eventiq.backend.common.exception.ForbiddenException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.config.LeadProperties;
import com.eventiq.backend.event.entity.Event;
import com.eventiq.backend.event.service.EventService;
import com.eventiq.backend.lead.dto.DisputeSubmitRequest;
import com.eventiq.backend.lead.entity.DisputeStatus;
import com.eventiq.backend.lead.entity.Lead;
import com.eventiq.backend.lead.entity.LeadDispute;
import com.eventiq.backend.lead.entity.LeadStatus;
import com.eventiq.backend.lead.entity.LeadUnlock;
import com.eventiq.backend.lead.repository.LeadDisputeRepository;
import com.eventiq.backend.lead.repository.LeadRepository;
import com.eventiq.backend.lead.repository.LeadUnlockRepository;
import com.eventiq.backend.payment.entity.PaymentPurpose;
import com.eventiq.backend.payment.entity.PaymentTransaction;
import com.eventiq.backend.payment.repository.PaymentTransactionRepository;
import com.eventiq.backend.payment.service.PaymentFailedEvent;
import com.eventiq.backend.payment.service.PaymentService;
import com.eventiq.backend.payment.service.PaymentSucceededEvent;
import com.eventiq.backend.user.service.UserService;
import com.eventiq.backend.vendor.entity.VendorProfile;
import com.eventiq.backend.vendor.service.VendorProfileService;
import com.eventiq.backend.wallet.service.WalletService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates the lead lifecycle end to end. The exclusivity lock itself
 * lives in {@link LeadLockService} (see its Javadoc for why that's a
 * separate bean); this class is everything around it — creation, the
 * unlock-initiation flow that calls out to payment/, reacting to payment
 * outcomes, and the dispute/refund flow from Section 5.3.
 */
@Service
@RequiredArgsConstructor
public class LeadService {

    private static final Logger log = LoggerFactory.getLogger(LeadService.class);

    private final LeadRepository leadRepository;
    private final LeadUnlockRepository leadUnlockRepository;
    private final LeadDisputeRepository leadDisputeRepository;
    private final LeadLockService leadLockService;
    private final LeadProperties leadProperties;
    private final EventService eventService;
    private final CommissionRuleService commissionRuleService;
    private final VendorProfileService vendorProfileService;
    private final PaymentService paymentService;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final WalletService walletService;
    private final UserService userService;
    private final com.eventiq.backend.notification.service.NotificationService notificationService;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final com.eventiq.backend.audit.service.AuditLogService auditLogService;

    /**
     * Opens a Lead for a newly submitted Event, snapshotting whichever
     * CommissionRule is currently active for that event type (Section 5.2).
     * Called by referral/ right after event creation — see
     * ReferralController.
     */
    @Transactional
    public Lead createFromEvent(UUID eventId) {
        if (leadRepository.findByEventId(eventId).isPresent()) {
            throw new ConflictException("LEAD_ALREADY_EXISTS", "A lead already exists for this event");
        }

        Event event = eventService.getById(eventId);
        CommissionRule rule = commissionRuleService.getActiveForEventType(event.getEventType().getId());

        Lead lead = new Lead();
        lead.setEvent(event);
        lead.setCommissionRule(rule);
        lead.setUnlockPriceSnapshot(rule.getUnlockPrice());
        lead.setStatus(LeadStatus.OPEN);

        Lead saved = leadRepository.save(lead);
        log.info("Lead {} opened for event {} at unlock price {}", saved.getId(), eventId, saved.getUnlockPriceSnapshot());
        return saved;
    }

    @Transactional(readOnly = true)
    public Lead getById(UUID leadId) {
        return leadRepository.findById(leadId).orElseThrow(() -> ResourceNotFoundException.of("Lead", leadId));
    }

    /**
     * The Section 6 contact-masking decision point: returns the full,
     * unmasked Event only to the referrer who submitted it or the vendor
     * who actually unlocked this specific lead (status must be UNLOCKED
     * and the requester's VendorProfile must match lockedVendorId — a
     * vendor who merely attempted and lost the unlock race, or who unlocked
     * a *different* lead, gets masked). Everyone else gets the
     * contact-masked view. This is the one place in the codebase that
     * decides "does this caller get to see the host's phone number", so
     * every future surface that shows event details for a lead (matching/'s
     * browse view, a future vendor dashboard) should route through this
     * rather than re-deriving the same authorization logic independently.
     */
    @Transactional(readOnly = true)
    public EventContactVisibility resolveContactVisibility(UUID leadId, UUID requesterId) {
        Lead lead = getById(leadId);
        Event event = lead.getEvent();

        if (event.getReferrer().getId().equals(requesterId)) {
            return new EventContactVisibility(event, true);
        }

        if (lead.getStatus() == LeadStatus.UNLOCKED && lead.getLockedVendorId() != null) {
            boolean requesterIsWinningVendor = vendorProfileService.findOwnedProfileId(requesterId)
                    .map(vendorProfileId -> vendorProfileId.equals(lead.getLockedVendorId()))
                    .orElse(false);
            if (requesterIsWinningVendor) {
                return new EventContactVisibility(event, true);
            }
        }

        return new EventContactVisibility(event, false);
    }

    public record EventContactVisibility(Event event, boolean contactVisible) {
    }

    /**
     * Public entry point for matching/: OPEN leads near a point, nearest
     * first. Returns (leadId, distanceMeters) pairs only — matching/
     * decides what to hydrate and how to mask it for display.
     */
    @Transactional(readOnly = true)
    public java.util.List<NearbyLead> findOpenLeadsNear(double latitude, double longitude, double radiusMeters, int limit) {
        return leadRepository.findOpenLeadsNear(latitude, longitude, radiusMeters, limit).stream()
                .map(row -> new NearbyLead((UUID) row[0], ((Number) row[1]).doubleValue()))
                .toList();
    }

    public record NearbyLead(UUID leadId, double distanceMeters) {
    }

    // -------------------------------------------------------------------
    // Read-only aggregates for analytics/ to call through
    // -------------------------------------------------------------------

    @Transactional(readOnly = true)
    public long countByStatus(LeadStatus status) {
        return leadRepository.countByStatus(status);
    }

    @Transactional(readOnly = true)
    public java.math.BigDecimal getPlatformUnlockRevenue() {
        return leadUnlockRepository.sumPaidAmountPlatformWide();
    }

    public record VendorUnlockStats(long unlockCount, java.math.BigDecimal totalSpent, long activeDisputeCount) {
    }

    @Transactional(readOnly = true)
    public VendorUnlockStats getVendorUnlockStats(UUID vendorProfileId) {
        long unlockCount = leadUnlockRepository.countByVendorId(vendorProfileId);
        java.math.BigDecimal totalSpent = leadUnlockRepository.sumPaidAmountForVendor(vendorProfileId);
        long activeDisputes = leadDisputeRepository.countByVendorIdAndStatus(vendorProfileId, DisputeStatus.PENDING);
        return new VendorUnlockStats(unlockCount, totalSpent, activeDisputes);
    }

    /**
     * Public entry point for review/: the two real User ids behind a
     * completed LeadUnlock (the referrer who submitted the event, and the
     * vendor who unlocked it). Used to validate that a "verified" review
     * (one anchored to a leadUnlockId) is actually between the two real
     * participants of that transaction, not an arbitrary pairing.
     *
     * Scoping note: the spec's Section 4 review contexts include
     * HOST_TO_VENDOR and VENDOR_TO_HOST, but the Host in this schema has no
     * user account at all (Event stores plain hostName/hostPhone/hostEmail
     * fields, not a FK to users) — there is no real "host" User id to be
     * either side of a review. In this implementation, HOST_TO_VENDOR
     * reviews are submitted by the referrer as the host's proxy (the
     * referrer is the one with both a real account and a direct
     * relationship to the host), and this method only ever validates the
     * generic "reviewer and reviewee are the two real participants of this
     * transaction" invariant — it does not attempt to enforce which
     * specific direction a given context label implies, since the schema
     * can't fully represent that distinction without a host account
     * concept this phase doesn't introduce.
     */
    @Transactional(readOnly = true)
    public UnlockParticipants getUnlockParticipants(UUID leadUnlockId) {
        LeadUnlock unlock = leadUnlockRepository.findById(leadUnlockId)
                .orElseThrow(() -> ResourceNotFoundException.of("LeadUnlock", leadUnlockId));
        Lead lead = getById(unlock.getLeadId());
        return new UnlockParticipants(lead.getEvent().getReferrer().getId(), unlock.getVendor().getUser().getId());
    }

    public record UnlockParticipants(UUID referrerUserId, UUID vendorUserId) {
        public boolean includes(UUID userId) {
            return referrerUserId.equals(userId) || vendorUserId.equals(userId);
        }

        public UUID otherParty(UUID userId) {
            return referrerUserId.equals(userId) ? vendorUserId : referrerUserId;
        }
    }

    /**
     * Vendor-initiated unlock attempt. This is the method Section 5.1
     * describes: locks the lead exclusively (via LeadLockService, its own
     * short transaction — see that class's Javadoc for why this method
     * itself is deliberately NOT @Transactional), then calls out to
     * payment/ to start the STK push. If payment initiation itself throws
     * (e.g. Daraja is unreachable, or invalid phone), the lock is reverted
     * immediately so the lead doesn't sit falsely PENDING_PAYMENT until the
     * reaper eventually catches it minutes later.
     *
     * The actual unlock (revealing contact details, crediting the
     * referrer) does NOT happen here — it happens in {@link #onPaymentSucceeded}
     * once Daraja confirms the payment, which is the only point Section 5.2
     * allows it to happen at.
     */
    public PaymentTransaction initiateUnlock(UUID leadId, UUID vendorUserId, String phone) {
        VendorProfile vendor = vendorProfileService.getByUserId(vendorUserId);
        if (!vendor.isVerified()) {
            throw new ForbiddenException("VENDOR_NOT_VERIFIED", "Only verified vendors can unlock leads");
        }

        Lead lead = leadLockService.lockForPayment(leadId, vendor.getId());

        try {
            return paymentService.initiateLeadUnlockPayment(lead.getId(), phone, lead.getUnlockPriceSnapshot());
        } catch (RuntimeException e) {
            log.warn("Payment initiation failed for lead {} vendor {} — reverting lock", leadId, vendor.getId(), e);
            leadLockService.releaseLockIfMatches(leadId, vendor.getId());
            throw new BadRequestException("UNLOCK_PAYMENT_INITIATION_FAILED", "Could not start payment: " + e.getMessage());
        }
    }

    /**
     * Reacts to a confirmed successful payment. Section 5.2's finalize
     * steps, in order: write the permanent LeadUnlock record (using the
     * commission snapshot, never live rates), credit the referrer's wallet,
     * and close the lead permanently. Defensive against double-processing:
     * if a LeadUnlock already exists for this lead, this is a no-op — the
     * upstream PaymentTransaction-level idempotency check in PaymentService
     * should already prevent this event from firing twice, but a second,
     * independent check here costs little and removes any doubt.
     */
    @EventListener
    @Transactional
    public void onPaymentSucceeded(PaymentSucceededEvent event) {
        if (event.purpose() != PaymentPurpose.LEAD_UNLOCK) {
            return;
        }

        UUID leadId = event.referenceId();
        if (leadUnlockRepository.findByLeadId(leadId).isPresent()) {
            log.info("Lead {} already has a LeadUnlock recorded — ignoring duplicate payment-succeeded event", leadId);
            return;
        }

        Lead lead = leadRepository.findByIdForUpdate(leadId)
                .orElseThrow(() -> ResourceNotFoundException.of("Lead", leadId));

        if (lead.getStatus() != LeadStatus.PENDING_PAYMENT || lead.getLockedVendorId() == null) {
            log.warn("Payment succeeded for lead {} but it is not in a lockable state (status={}) — not finalizing",
                    leadId, lead.getStatus());
            return;
        }

        VendorProfile vendor = vendorProfileService.getById(lead.getLockedVendorId());
        PaymentTransaction paymentTransaction = paymentTransactionRepository.findById(event.paymentTransactionId())
                .orElseThrow(() -> ResourceNotFoundException.of("PaymentTransaction", event.paymentTransactionId()));

        lead.setStatus(LeadStatus.UNLOCKED);
        lead.setUnlockedAt(Instant.now());
        leadRepository.save(lead);

        LeadUnlock unlock = new LeadUnlock();
        unlock.setLeadId(lead.getId());
        unlock.setVendor(vendor);
        unlock.setPaymentTransaction(paymentTransaction);
        unlock.setPaidAmount(event.amount());
        LeadUnlock savedUnlock = leadUnlockRepository.save(unlock);

        eventPublisher.publishEvent(new LeadUnlockedEvent(
                savedUnlock.getId(), vendor.getUser().getId(), lead.getEvent().getReferrer().getId()));

        walletService.credit(
                lead.getEvent().getReferrer().getId(),
                lead.getCommissionRule().getReferrerShare(),
                "LEAD_UNLOCK", lead.getId(),
                "Referral commission for lead " + lead.getId());

        // Platform's own share (unlockPriceSnapshot - referrerShare) is
        // recognized as revenue implicitly — there is no separate
        // "platform wallet" ledger in this iteration. If/when a platform
        // revenue report is needed, it's derivable from
        // commission_rules.platform_share × count of lead_unlocks per rule,
        // rather than duplicating that value into a wallet-shaped table
        // that would need its own reconciliation.
        log.info("Lead {} unlocked by vendor {} for {} (referrer credited {})",
                lead.getId(), vendor.getId(), event.amount(), lead.getCommissionRule().getReferrerShare());

        notificationService.notify(
                lead.getEvent().getReferrer().getId(),
                com.eventiq.backend.notification.entity.NotificationType.LEAD_UNLOCKED_WALLET_CREDITED,
                "Your lead was unlocked",
                "A vendor unlocked your lead and your wallet has been credited " + lead.getCommissionRule().getReferrerShare() + ".");

        notificationService.notify(
                vendor.getUser().getId(),
                com.eventiq.backend.notification.entity.NotificationType.CONTACT_DETAILS_UNLOCKED,
                "Contact details unlocked",
                "You can now view the host's contact details for this lead.");

        auditLogService.recordBestEffort(null, "LEAD_UNLOCKED", "LEAD", lead.getId(),
                Map.of("status", "PENDING_PAYMENT"),
                Map.of("status", "UNLOCKED", "vendorId", vendor.getId().toString(), "paidAmount", event.amount()));
    }

    /** Payment failed or was cancelled — release the lock immediately rather than waiting for the reaper. */
    @EventListener
    public void onPaymentFailed(PaymentFailedEvent event) {
        if (event.purpose() != PaymentPurpose.LEAD_UNLOCK) {
            return;
        }
        log.info("Payment failed for lead {}: {}", event.referenceId(), event.reason());
        leadLockService.releaseIfPending(event.referenceId());
    }

    /**
     * The reaper: reverts any PENDING_PAYMENT lock whose TTL has expired
     * without a Daraja callback ever arriving (STK push timeout/cancellation
     * with no webhook, or a webhook that got lost). See
     * {@code LeadExpiryReaperScheduler} for the actual @Scheduled trigger —
     * kept separate from this method so the scheduling concern doesn't leak
     * into this service's own tests.
     */
    @Transactional
    public int reapExpiredPaymentLocks() {
        var expiredIds = leadRepository.findExpiredPendingPaymentLeadIds(Instant.now());
        int released = 0;
        for (UUID leadId : expiredIds) {
            if (leadLockService.releaseIfPending(leadId)) {
                released++;
            }
        }
        if (released > 0) {
            log.info("Reaper released {} expired payment lock(s)", released);
        }
        return released;
    }

    // -------------------------------------------------------------------
    // Disputes / refunds (Section 5.3)
    // -------------------------------------------------------------------

    @Transactional
    public LeadDispute submitDispute(UUID vendorUserId, UUID leadUnlockId, DisputeSubmitRequest request) {
        VendorProfile vendor = vendorProfileService.getByUserId(vendorUserId);
        LeadUnlock unlock = leadUnlockRepository.findById(leadUnlockId)
                .orElseThrow(() -> ResourceNotFoundException.of("LeadUnlock", leadUnlockId));

        if (!unlock.getVendor().getId().equals(vendor.getId())) {
            throw new ForbiddenException("NOT_UNLOCK_OWNER", "You did not unlock this lead");
        }
        if (leadDisputeRepository.findByLeadUnlockId(leadUnlockId).isPresent()) {
            throw new ConflictException("DISPUTE_ALREADY_EXISTS", "A dispute already exists for this lead unlock");
        }

        Instant claimDeadline = unlock.getUnlockedAt().plus(leadProperties.getDisputeClaimWindowHours(), ChronoUnit.HOURS);
        if (Instant.now().isAfter(claimDeadline)) {
            throw new BadRequestException("DISPUTE_WINDOW_EXPIRED",
                    "Disputes must be filed within " + leadProperties.getDisputeClaimWindowHours() + " hours of unlock");
        }

        LeadDispute dispute = new LeadDispute();
        dispute.setLeadUnlockId(leadUnlockId);
        dispute.setVendor(vendor);
        dispute.setReasonCode(request.reasonCode());
        dispute.setEvidenceNotes(request.evidenceNotes());
        dispute.setStatus(DisputeStatus.PENDING);

        LeadDispute saved = leadDisputeRepository.save(dispute);
        log.info("Vendor {} filed dispute {} for lead unlock {} ({})", vendor.getId(), saved.getId(), leadUnlockId, request.reasonCode());
        return saved;
    }

    /**
     * Admin approval: refunds the vendor's payment as wallet credit,
     * absorbed from the platform's share — the referrer's original
     * commission is never clawed back (Section 5.3). Enforces the rolling
     * 30-day free-refund cap: once a vendor has hit it, further disputes
     * require the {@code resolutionNote} to reflect manual override
     * reasoning rather than being silently auto-approved — in this
     * iteration there is no auto-approval path at all (that's fraud/'s job
     * in Phase 5), so this cap currently manifests as a hard block an admin
     * must consciously reason about, not a code path that bypasses this
     * method.
     */
    @Transactional
    public LeadDispute approveDispute(UUID disputeId, UUID adminUserId, String resolutionNote) {
        LeadDispute dispute = getPendingDisputeOrThrow(disputeId);

        long recentApprovedCount = leadDisputeRepository.countApprovedDisputesForVendorSince(
                dispute.getVendor().getId(), Instant.now().minus(30, ChronoUnit.DAYS));
        if (recentApprovedCount >= leadProperties.getMaxFreeRefundsPer30Days() && (resolutionNote == null || resolutionNote.isBlank())) {
            throw new BadRequestException("REFUND_CAP_REACHED",
                    "This vendor has reached the free-refund cap for the last 30 days ("
                    + recentApprovedCount + "/" + leadProperties.getMaxFreeRefundsPer30Days()
                    + "). Provide a resolutionNote explaining the manual override to proceed.");
        }

        LeadUnlock unlock = leadUnlockRepository.findById(dispute.getLeadUnlockId())
                .orElseThrow(() -> ResourceNotFoundException.of("LeadUnlock", dispute.getLeadUnlockId()));

        walletService.reverseCredit(
                unlock.getVendor().getUser().getId(), unlock.getPaidAmount(), dispute.getId(),
                "Refund for lead unlock " + unlock.getId() + " (dispute " + dispute.getId() + ")");

        dispute.setStatus(DisputeStatus.APPROVED);
        dispute.setResolvedBy(userService.getById(adminUserId));
        dispute.setResolvedAt(Instant.now());
        dispute.setResolutionNote(resolutionNote);
        LeadDispute saved = leadDisputeRepository.save(dispute);

        log.info("Dispute {} approved by admin {} — refunded {} to vendor {}",
                disputeId, adminUserId, unlock.getPaidAmount(), unlock.getVendor().getId());

        notificationService.notify(
                unlock.getVendor().getUser().getId(),
                com.eventiq.backend.notification.entity.NotificationType.DISPUTE_APPROVED,
                "Your refund was approved",
                "Your dispute was approved and " + unlock.getPaidAmount() + " has been credited back to your wallet.");

        auditLogService.recordBestEffort(adminUserId, "DISPUTE_APPROVED", "LEAD_DISPUTE", dispute.getId(),
                Map.of("status", "PENDING"),
                Map.of("status", "APPROVED", "refundedAmount", unlock.getPaidAmount(), "resolutionNote", resolutionNote != null ? resolutionNote : ""));

        return saved;
    }

    @Transactional
    public LeadDispute rejectDispute(UUID disputeId, UUID adminUserId, String resolutionNote) {
        LeadDispute dispute = getPendingDisputeOrThrow(disputeId);
        dispute.setStatus(DisputeStatus.REJECTED);
        dispute.setResolvedBy(userService.getById(adminUserId));
        dispute.setResolvedAt(Instant.now());
        dispute.setResolutionNote(resolutionNote);
        LeadDispute saved = leadDisputeRepository.save(dispute);

        notificationService.notify(
                dispute.getVendor().getUser().getId(),
                com.eventiq.backend.notification.entity.NotificationType.DISPUTE_REJECTED,
                "Your dispute was rejected",
                resolutionNote != null ? resolutionNote : "Your dispute was reviewed and rejected.");

        auditLogService.recordBestEffort(adminUserId, "DISPUTE_REJECTED", "LEAD_DISPUTE", dispute.getId(),
                Map.of("status", "PENDING"), Map.of("status", "REJECTED", "resolutionNote", resolutionNote != null ? resolutionNote : ""));

        return saved;
    }

    private LeadDispute getPendingDisputeOrThrow(UUID disputeId) {
        LeadDispute dispute = leadDisputeRepository.findById(disputeId)
                .orElseThrow(() -> ResourceNotFoundException.of("LeadDispute", disputeId));
        if (dispute.getStatus() != DisputeStatus.PENDING) {
            throw new ConflictException("DISPUTE_NOT_PENDING", "This dispute has already been resolved");
        }
        return dispute;
    }
}
