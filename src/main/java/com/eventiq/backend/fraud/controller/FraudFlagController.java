package com.eventiq.backend.fraud.controller;

import com.eventiq.backend.fraud.dto.FraudFlagResponse;
import com.eventiq.backend.fraud.entity.FraudFlag;
import com.eventiq.backend.fraud.service.FraudCheckService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/fraud-flags")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('FRAUD_REVIEW')")
@Tag(name = "Fraud Flags", description = "Advisory rule-based risk signals for admin review")
public class FraudFlagController {

    private final FraudCheckService fraudCheckService;

    @GetMapping("/unreviewed")
    @Operation(summary = "List unreviewed fraud flags, oldest first")
    public ResponseEntity<List<FraudFlagResponse>> listUnreviewed() {
        return ResponseEntity.ok(fraudCheckService.listUnreviewed().stream().map(this::toResponse).toList());
    }

    @PatchMapping("/{flagId}/reviewed")
    @Operation(summary = "Mark a fraud flag as reviewed")
    public ResponseEntity<FraudFlagResponse> markReviewed(@PathVariable UUID flagId) {
        return ResponseEntity.ok(toResponse(fraudCheckService.markReviewed(flagId)));
    }

    private FraudFlagResponse toResponse(FraudFlag flag) {
        return new FraudFlagResponse(
                flag.getId(), flag.getTargetType().name(), flag.getTargetId(), flag.getRuleCode(),
                flag.getRiskScore(), flag.getReason(), flag.isReviewed(), flag.getCreatedAt());
    }
}
