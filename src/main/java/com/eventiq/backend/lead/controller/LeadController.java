package com.eventiq.backend.lead.controller;

import com.eventiq.backend.event.dto.EventResponse;
import com.eventiq.backend.event.mapper.EventMapper;
import com.eventiq.backend.lead.dto.DisputeDecisionRequest;
import com.eventiq.backend.lead.dto.DisputeResponse;
import com.eventiq.backend.lead.dto.DisputeSubmitRequest;
import com.eventiq.backend.lead.dto.LeadResponse;
import com.eventiq.backend.lead.dto.UnlockInitiationRequest;
import com.eventiq.backend.lead.dto.UnlockInitiationResponse;
import com.eventiq.backend.lead.entity.Lead;
import com.eventiq.backend.lead.entity.LeadDispute;
import com.eventiq.backend.lead.service.LeadService;
import com.eventiq.backend.payment.entity.PaymentTransaction;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Leads", description = "Lead unlock (Section 5.1 exclusivity flow) and dispute/refund handling")
public class LeadController {

    private final LeadService leadService;
    private final EventMapper eventMapper;

    @GetMapping("/api/v1/leads/{leadId}")
    @Operation(summary = "Get a lead's current status")
    public ResponseEntity<LeadResponse> getById(@PathVariable UUID leadId) {
        return ResponseEntity.ok(toResponse(leadService.getById(leadId)));
    }

    @GetMapping("/api/v1/leads/{leadId}/event")
    @Operation(summary = "Get the event behind a lead — contact details are only revealed to the referrer or the winning vendor")
    public ResponseEntity<EventResponse> getEventForLead(@PathVariable UUID leadId, Authentication authentication) {
        var visibility = leadService.resolveContactVisibility(leadId, userId(authentication));
        var response = visibility.contactVisible()
                ? eventMapper.toResponse(visibility.event())
                : eventMapper.toMaskedResponse(visibility.event());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/api/v1/leads/{leadId}/unlock")
    @PreAuthorize("hasRole('VENDOR') and hasAuthority('LEAD_UNLOCK')")
    @Operation(summary = "Initiate exclusive unlock payment for a lead (STK push)")
    public ResponseEntity<UnlockInitiationResponse> initiateUnlock(
            @PathVariable UUID leadId, @Valid @RequestBody UnlockInitiationRequest request, Authentication authentication) {
        PaymentTransaction transaction = leadService.initiateUnlock(leadId, userId(authentication), request.phoneNumber());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(new UnlockInitiationResponse(
                leadId, transaction.getId(), transaction.getCheckoutRequestId(),
                "Payment request sent — approve the M-Pesa prompt on your phone to complete the unlock."));
    }

    @PostMapping("/api/v1/lead-unlocks/{leadUnlockId}/disputes")
    @PreAuthorize("hasRole('VENDOR')")
    @Operation(summary = "File a refund dispute for a lead unlock")
    public ResponseEntity<DisputeResponse> submitDispute(
            @PathVariable UUID leadUnlockId, @Valid @RequestBody DisputeSubmitRequest request, Authentication authentication) {
        LeadDispute dispute = leadService.submitDispute(userId(authentication), leadUnlockId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(dispute));
    }

    @PatchMapping("/api/v1/admin/disputes/{disputeId}/approve")
    @PreAuthorize("hasAuthority('DISPUTE_REVIEW')")
    @Operation(summary = "Approve a dispute, refunding the vendor as wallet credit absorbed by the platform")
    public ResponseEntity<DisputeResponse> approveDispute(
            @PathVariable UUID disputeId, @Valid @RequestBody DisputeDecisionRequest request, Authentication authentication) {
        LeadDispute dispute = leadService.approveDispute(disputeId, userId(authentication), request.resolutionNote());
        return ResponseEntity.ok(toResponse(dispute));
    }

    @PatchMapping("/api/v1/admin/disputes/{disputeId}/reject")
    @PreAuthorize("hasAuthority('DISPUTE_REVIEW')")
    @Operation(summary = "Reject a dispute")
    public ResponseEntity<DisputeResponse> rejectDispute(
            @PathVariable UUID disputeId, @Valid @RequestBody DisputeDecisionRequest request, Authentication authentication) {
        LeadDispute dispute = leadService.rejectDispute(disputeId, userId(authentication), request.resolutionNote());
        return ResponseEntity.ok(toResponse(dispute));
    }

    private LeadResponse toResponse(Lead lead) {
        return new LeadResponse(
                lead.getId(), lead.getEvent().getId(), lead.getStatus().name(),
                lead.getUnlockPriceSnapshot(), lead.getPaymentLockExpiresAt(), lead.getUnlockedAt());
    }

    private DisputeResponse toResponse(LeadDispute dispute) {
        return new DisputeResponse(
                dispute.getId(), dispute.getLeadUnlockId(), dispute.getReasonCode().name(),
                dispute.getEvidenceNotes(), dispute.getStatus().name(), dispute.getResolutionNote(),
                dispute.getCreatedAt(), dispute.getResolvedAt());
    }

    private UUID userId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
