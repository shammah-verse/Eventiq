package com.eventiq.backend.payment.controller;

import com.eventiq.backend.payment.service.PaymentService;
import com.eventiq.backend.wallet.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The explicit, separate "actually send the money" step after
 * WalletController's approve endpoint has reserved the funds. Kept as two
 * distinct manual admin actions rather than auto-chaining approval straight
 * into a B2C call, matching Section 5.4's own cautious framing:
 * "processed via Daraja B2C by a scheduled job or manual admin trigger
 * (start with manual admin approval for v1; automate once you've observed
 * real failure patterns)".
 */
@RestController
@RequestMapping("/api/v1/admin/withdrawals")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('WALLET_WITHDRAW_APPROVE')")
@Tag(name = "Withdrawal Payouts", description = "Admin-triggered Daraja B2C payout for approved withdrawals")
public class WithdrawalPayoutController {

    private final WalletService walletService;
    private final PaymentService paymentService;

    @PostMapping("/{withdrawalId}/process")
    @Operation(summary = "Trigger the Daraja B2C transfer for an approved withdrawal")
    public ResponseEntity<Void> process(@PathVariable UUID withdrawalId) {
        var withdrawal = walletService.getApprovedForProcessing(withdrawalId);
        paymentService.initiateWithdrawalPayout(withdrawal, withdrawal.getPhoneNumber());
        return ResponseEntity.accepted().build();
    }
}
