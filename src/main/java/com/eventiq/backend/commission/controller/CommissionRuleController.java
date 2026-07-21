package com.eventiq.backend.commission.controller;

import com.eventiq.backend.commission.dto.CommissionRuleRequest;
import com.eventiq.backend.commission.dto.CommissionRuleResponse;
import com.eventiq.backend.commission.entity.CommissionRule;
import com.eventiq.backend.commission.service.CommissionRuleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/commission-rules")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('COMMISSION_MANAGE')")
@Tag(name = "Commission Rules", description = "Admin management of per-event-type lead unlock pricing")
public class CommissionRuleController {

    private final CommissionRuleService commissionRuleService;

    @PostMapping
    @Operation(summary = "Create and activate a new commission rule for an event type")
    public ResponseEntity<CommissionRuleResponse> create(
            @Valid @RequestBody CommissionRuleRequest request, Authentication authentication) {
        CommissionRule rule = commissionRuleService.createAndActivate(request, (UUID) authentication.getPrincipal());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(rule));
    }

    private CommissionRuleResponse toResponse(CommissionRule rule) {
        return new CommissionRuleResponse(
                rule.getId(), rule.getEventType().getId(), rule.getUnlockPrice(),
                rule.getReferrerShare(), rule.getPlatformShare(), rule.getEffectiveFrom(), rule.isActive());
    }
}
