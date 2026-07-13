package com.eventiq.backend.wallet.controller;

import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.wallet.dto.WalletResponse;
import com.eventiq.backend.wallet.dto.WalletTransactionResponse;
import com.eventiq.backend.wallet.dto.WithdrawalDecisionRequest;
import com.eventiq.backend.wallet.dto.WithdrawalRequestCreateRequest;
import com.eventiq.backend.wallet.dto.WithdrawalResponse;
import com.eventiq.backend.wallet.entity.Wallet;
import com.eventiq.backend.wallet.entity.WalletTransaction;
import com.eventiq.backend.wallet.entity.WithdrawalRequest;
import com.eventiq.backend.wallet.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Wallet", description = "Wallet balance, transaction history, and withdrawal requests")
public class WalletController {

    private final WalletService walletService;

    @GetMapping("/api/v1/wallet/me")
    @Operation(summary = "Get the current user's wallet balance")
    public ResponseEntity<WalletResponse> getOwnWallet(Authentication authentication) {
        Wallet wallet = walletService.getOrCreateForUser(userId(authentication));
        return ResponseEntity.ok(toResponse(wallet));
    }

    @GetMapping("/api/v1/wallet/me/transactions")
    @Operation(summary = "List the current user's wallet transactions, most recent first")
    public ResponseEntity<CursorPage<WalletTransactionResponse>> listOwnTransactions(
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit,
            Authentication authentication) {
        var page = walletService.listTransactions(userId(authentication), cursor, limit);
        var mapped = page.items().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(new CursorPage<>(mapped, page.nextCursor(), page.hasMore()));
    }

    @PostMapping("/api/v1/wallet/me/withdrawals")
    @Operation(summary = "Request a withdrawal of available wallet balance")
    public ResponseEntity<WithdrawalResponse> requestWithdrawal(
            @Valid @RequestBody WithdrawalRequestCreateRequest request, Authentication authentication) {
        var withdrawal = walletService.requestWithdrawal(userId(authentication), request.amount(), request.phoneNumber());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(withdrawal));
    }

    @GetMapping("/api/v1/wallet/me/withdrawals")
    @Operation(summary = "List the current user's withdrawal requests")
    public ResponseEntity<List<WithdrawalResponse>> listOwnWithdrawals(Authentication authentication) {
        var withdrawals = walletService.listOwnWithdrawals(userId(authentication)).stream()
                .map(this::toResponse)
                .toList();
        return ResponseEntity.ok(withdrawals);
    }

    @GetMapping("/api/v1/admin/withdrawals/pending")
    @PreAuthorize("hasAuthority('WITHDRAWAL_REVIEW')")
    @Operation(summary = "List all pending withdrawal requests awaiting admin review")
    public ResponseEntity<List<WithdrawalResponse>> listPendingWithdrawals() {
        var withdrawals = walletService.listPending().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(withdrawals);
    }

    @PatchMapping("/api/v1/admin/withdrawals/{withdrawalId}/approve")
    @PreAuthorize("hasAuthority('WALLET_WITHDRAW_APPROVE')")
    @Operation(summary = "Approve a pending withdrawal (reserves the funds; payout is triggered separately)")
    public ResponseEntity<WithdrawalResponse> approveWithdrawal(
            @PathVariable UUID withdrawalId, Authentication authentication) {
        var withdrawal = walletService.approveWithdrawal(withdrawalId, userId(authentication));
        return ResponseEntity.ok(toResponse(withdrawal));
    }

    @PatchMapping("/api/v1/admin/withdrawals/{withdrawalId}/reject")
    @PreAuthorize("hasAuthority('WALLET_WITHDRAW_APPROVE')")
    @Operation(summary = "Reject a pending withdrawal")
    public ResponseEntity<WithdrawalResponse> rejectWithdrawal(
            @PathVariable UUID withdrawalId, @Valid @RequestBody WithdrawalDecisionRequest request, Authentication authentication) {
        var withdrawal = walletService.rejectWithdrawal(withdrawalId, userId(authentication), request.reason());
        return ResponseEntity.ok(toResponse(withdrawal));
    }

    private WalletResponse toResponse(Wallet wallet) {
        return new WalletResponse(wallet.getId(), wallet.getBalance(), wallet.getCurrency());
    }

    private WalletTransactionResponse toResponse(WalletTransaction transaction) {
        return new WalletTransactionResponse(
                transaction.getId(), transaction.getType().name(), transaction.getAmount(),
                transaction.getReferenceType(), transaction.getReferenceId(),
                transaction.getDescription(), transaction.getCreatedAt());
    }

    private WithdrawalResponse toResponse(WithdrawalRequest request) {
        return new WithdrawalResponse(
                request.getId(), request.getAmount(), request.getStatus().name(), request.getMethod(),
                request.getRequestedAt(), request.getProcessedAt(), request.getFailureReason());
    }

    private UUID userId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
