package com.eventiq.backend.wallet.service;

import com.eventiq.backend.common.exception.BadRequestException;
import com.eventiq.backend.common.exception.ConflictException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.common.dto.CursorCodec;
import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.user.entity.User;
import com.eventiq.backend.user.service.UserService;
import com.eventiq.backend.wallet.entity.Wallet;
import com.eventiq.backend.wallet.entity.WalletTransaction;
import com.eventiq.backend.wallet.entity.WalletTransactionType;
import com.eventiq.backend.wallet.entity.WithdrawalRequest;
import com.eventiq.backend.wallet.entity.WithdrawalStatus;
import com.eventiq.backend.wallet.repository.WalletRepository;
import com.eventiq.backend.wallet.repository.WalletTransactionRepository;
import com.eventiq.backend.wallet.repository.WithdrawalRequestRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns every wallet balance mutation in the system. Two guarantees this
 * class exists to provide, both load-bearing for Section 5:
 *
 * <p><b>1. Serialized balance updates.</b> {@link #credit} and
 * {@link #debit} acquire a {@code SELECT ... FOR UPDATE} lock on the wallet
 * row (via {@code WalletRepository.findByUserIdForUpdate}) before reading
 * or writing {@code balance}. Any concurrent call touching the same wallet
 * blocks until the first transaction commits, so two simultaneous credits
 * (e.g. a lead-unlock commission and, separately, a refund reversal landing
 * at the same moment) can never race and drop one of them — read-modify-write
 * on {@code balance} happens atomically per wallet.
 *
 * <p><b>2. Idempotency.</b> Every mutation is tied to a
 * {@code (referenceType, referenceId, type)} triple that is unique at the
 * database level (see V3 migration). Before writing, this class checks
 * whether that exact transaction already exists — while still holding the
 * wallet lock, so the check-then-act is race-free — and if so, treats the
 * call as an idempotent no-op rather than double-applying it. This is what
 * makes it safe for {@code payment/}'s Daraja callback handler to call
 * {@code credit(...)} on every webhook delivery, including retries, without
 * ever double-crediting a wallet (Section 5.4: "Idempotency is mandatory on
 * all payment callback endpoints").
 */
@Service
@RequiredArgsConstructor
public class WalletService {

    private static final Logger log = LoggerFactory.getLogger(WalletService.class);
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final WithdrawalRequestRepository withdrawalRequestRepository;
    private final UserService userService;
    private final com.eventiq.backend.notification.service.NotificationService notificationService;
    private final com.eventiq.backend.audit.service.AuditLogService auditLogService;
    private final com.eventiq.backend.fraud.service.FraudCheckService fraudCheckService;

    @Transactional(readOnly = true)
    public java.math.BigDecimal getTotalPlatformBalance() {
        return walletRepository.sumAllBalances();
    }

    @Transactional
    public Wallet getOrCreateForUser(UUID userId) {
        return walletRepository.findByUserId(userId)
                .orElseGet(() -> {
                    User user = userService.getById(userId);
                    Wallet wallet = new Wallet();
                    wallet.setUser(user);
                    return walletRepository.save(wallet);
                });
    }

    /**
     * Credits a wallet. Idempotent on {@code (referenceType, referenceId, CREDIT)}.
     *
     * @return the resulting transaction, or the pre-existing one if this
     *         exact credit was already applied
     */
    @Transactional
    public WalletTransaction credit(UUID userId, BigDecimal amount, String referenceType, UUID referenceId, String description) {
        return mutate(userId, WalletTransactionType.CREDIT, amount, referenceType, referenceId, description);
    }

    /**
     * Debits a wallet. Idempotent on {@code (referenceType, referenceId, DEBIT)}.
     * Throws if the debit would take the balance negative — callers must
     * ensure sufficient funds are checked as part of their own business
     * rule (e.g. withdrawal approval) before calling this.
     */
    @Transactional
    public WalletTransaction debit(UUID userId, BigDecimal amount, String referenceType, UUID referenceId, String description) {
        return mutate(userId, WalletTransactionType.DEBIT, amount, referenceType, referenceId, description);
    }

    /** Used specifically for reversing a prior credit on refund approval — see Section 5.3. */
    @Transactional
    public WalletTransaction reverseCredit(UUID userId, BigDecimal amount, UUID disputeId, String description) {
        return mutate(userId, WalletTransactionType.REFUND_REVERSAL, amount, "DISPUTE", disputeId, description);
    }

    private WalletTransaction mutate(
            UUID userId, WalletTransactionType type, BigDecimal amount, String referenceType, UUID referenceId, String description) {
        if (amount == null || amount.signum() <= 0) {
            throw new BadRequestException("INVALID_AMOUNT", "Amount must be greater than zero");
        }

        // Ensure a wallet exists before attempting to lock it — getOrCreateForUser
        // is its own short transaction-scoped operation; the subsequent lock
        // read happens inside this method's transaction.
        getOrCreateForUser(userId);
        Wallet wallet = walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found for user " + userId));

        Optional<WalletTransaction> existing = walletTransactionRepository
                .findByReferenceTypeAndReferenceIdAndType(referenceType, referenceId, type);
        if (existing.isPresent()) {
            log.info("Wallet {} mutation ({}, {}, {}) already applied — idempotent no-op", wallet.getId(), referenceType, referenceId, type);
            return existing.get();
        }

        boolean isCredit = type == WalletTransactionType.CREDIT || type == WalletTransactionType.REFUND_REVERSAL;
        BigDecimal newBalance = isCredit ? wallet.getBalance().add(amount) : wallet.getBalance().subtract(amount);
        if (newBalance.signum() < 0) {
            throw new ConflictException("INSUFFICIENT_BALANCE", "This operation would take the wallet balance negative");
        }
        wallet.setBalance(newBalance);
        walletRepository.save(wallet);

        WalletTransaction transaction = new WalletTransaction();
        transaction.setWallet(wallet);
        transaction.setType(type);
        transaction.setAmount(amount);
        transaction.setReferenceType(referenceType);
        transaction.setReferenceId(referenceId);
        transaction.setDescription(description);

        WalletTransaction saved = walletTransactionRepository.save(transaction);
        log.info("Wallet {} {} {} (ref {}:{}) — new balance {}",
                wallet.getId(), type, amount, referenceType, referenceId, newBalance);

        // actorId is null here — these mutations are system-triggered
        // (e.g. a lead unlock crediting the referrer), not performed "by"
        // an admin or the account holder themselves, so there is no
        // meaningful human actor to attribute this to.
        auditLogService.recordBestEffort(null, "WALLET_" + type, "WALLET_TRANSACTION", saved.getId(),
                null, Map.of("amount", amount, "referenceType", referenceType, "referenceId", referenceId.toString(), "newBalance", newBalance));

        return saved;
    }

    @Transactional(readOnly = true)
    public CursorPage<WalletTransaction> listTransactions(UUID userId, String cursor, Integer limit) {
        Wallet wallet = getOrCreateForUser(userId);
        int pageSize = normalizePageSize(limit);
        CursorCodec.Cursor decoded = cursor != null ? CursorCodec.decode(cursor) : null;

        List<WalletTransaction> rows = walletTransactionRepository.findByWalletIdWithCursor(
                wallet.getId(),
                decoded != null ? decoded.createdAt() : null,
                decoded != null ? decoded.id() : null,
                PageRequest.of(0, pageSize + 1));

        boolean hasMore = rows.size() > pageSize;
        List<WalletTransaction> page = hasMore ? rows.subList(0, pageSize) : rows;
        String nextCursor = hasMore
                ? CursorCodec.encode(page.get(page.size() - 1).getCreatedAt(), page.get(page.size() - 1).getId())
                : null;

        return new CursorPage<>(page, nextCursor, hasMore);
    }

    /**
     * Creates a withdrawal request. Per Section 5.4, this does NOT move any
     * money yet — it just reserves the request for admin review. The
     * requested amount is validated against the current balance at request
     * time, but the actual debit only happens when an admin approves it
     * (see {@code WithdrawalService} in payment/, which performs the debit
     * + triggers the Daraja B2C transfer together).
     */
    @Transactional
    public WithdrawalRequest requestWithdrawal(UUID userId, BigDecimal amount, String phoneNumber) {
        if (amount == null || amount.signum() <= 0) {
            throw new BadRequestException("INVALID_AMOUNT", "Amount must be greater than zero");
        }
        if (phoneNumber == null || phoneNumber.isBlank()) {
            throw new BadRequestException("INVALID_PHONE", "A phone number is required for M-Pesa payout");
        }
        Wallet wallet = walletRepository.findByUserIdForUpdate(userId)
                .orElseGet(() -> getOrCreateForUser(userId));

        if (wallet.getBalance().compareTo(amount) < 0) {
            throw new ConflictException("INSUFFICIENT_BALANCE", "Withdrawal amount exceeds available balance");
        }

        WithdrawalRequest request = new WithdrawalRequest();
        request.setWallet(wallet);
        request.setAmount(amount);
        request.setPhoneNumber(phoneNumber);
        request.setStatus(WithdrawalStatus.PENDING);
        WithdrawalRequest saved = withdrawalRequestRepository.save(request);

        int priorCompletedCount = (int) withdrawalRequestRepository.countByWalletIdAndStatus(wallet.getId(), WithdrawalStatus.COMPLETED);
        int requestsInLast24h = (int) withdrawalRequestRepository.countByWalletIdAndRequestedAtAfter(
                wallet.getId(), java.time.Instant.now().minus(24, java.time.temporal.ChronoUnit.HOURS));
        fraudCheckService.assessWithdrawalRisk(saved.getId(), wallet.getId(), amount, priorCompletedCount, requestsInLast24h);

        return saved;
    }

    @Transactional(readOnly = true)
    public List<WithdrawalRequest> listOwnWithdrawals(UUID userId) {
        Wallet wallet = getOrCreateForUser(userId);
        return withdrawalRequestRepository.findByWalletIdOrderByRequestedAtDesc(wallet.getId());
    }

    @Transactional(readOnly = true)
    public List<WithdrawalRequest> listPending() {
        return withdrawalRequestRepository.findByStatusOrderByRequestedAtAsc(WithdrawalStatus.PENDING);
    }

    /**
     * Admin approves a pending withdrawal. Debits the wallet immediately
     * (reserving the funds) so the same balance can't be spent twice while
     * the actual Daraja B2C transfer is in flight — payment/'s
     * WithdrawalPaymentService is what triggers that transfer next, calling
     * back into {@link #markProcessing} / {@link #markCompleted} /
     * {@link #markFailed} as the transfer progresses.
     */
    @Transactional
    public WithdrawalRequest approveWithdrawal(UUID withdrawalRequestId, UUID adminUserId) {
        WithdrawalRequest request = getPendingOrThrow(withdrawalRequestId);

        debit(request.getWallet().getUser().getId(), request.getAmount(), "WITHDRAWAL", request.getId(),
                "Withdrawal request " + request.getId() + " approved");

        request.setStatus(WithdrawalStatus.APPROVED);
        request.setProcessedBy(userService.getById(adminUserId));
        request.setProcessedAt(java.time.Instant.now());
        WithdrawalRequest saved = withdrawalRequestRepository.save(request);

        auditLogService.recordBestEffort(adminUserId, "WITHDRAWAL_APPROVED", "WITHDRAWAL_REQUEST", request.getId(),
                Map.of("status", "PENDING"), Map.of("status", "APPROVED", "amount", request.getAmount()));

        return saved;
    }

    @Transactional
    public WithdrawalRequest rejectWithdrawal(UUID withdrawalRequestId, UUID adminUserId, String reason) {
        WithdrawalRequest request = getPendingOrThrow(withdrawalRequestId);
        request.setStatus(WithdrawalStatus.REJECTED);
        request.setProcessedBy(userService.getById(adminUserId));
        request.setProcessedAt(java.time.Instant.now());
        request.setFailureReason(reason);
        WithdrawalRequest saved = withdrawalRequestRepository.save(request);

        auditLogService.recordBestEffort(adminUserId, "WITHDRAWAL_REJECTED", "WITHDRAWAL_REQUEST", request.getId(),
                Map.of("status", "PENDING"), Map.of("status", "REJECTED", "reason", reason != null ? reason : ""));

        return saved;
    }

    @Transactional
    public WithdrawalRequest markProcessing(UUID withdrawalRequestId, String darajaConversationId) {
        WithdrawalRequest request = getById(withdrawalRequestId);
        request.setStatus(WithdrawalStatus.PROCESSING);
        request.setDarajaConversationId(darajaConversationId);
        return withdrawalRequestRepository.save(request);
    }

    @Transactional
    public WithdrawalRequest markCompleted(UUID withdrawalRequestId) {
        WithdrawalRequest request = getById(withdrawalRequestId);
        request.setStatus(WithdrawalStatus.COMPLETED);
        request.setProcessedAt(java.time.Instant.now());
        WithdrawalRequest saved = withdrawalRequestRepository.save(request);
        notificationService.notify(
                request.getWallet().getUser().getId(),
                com.eventiq.backend.notification.entity.NotificationType.WITHDRAWAL_COMPLETED,
                "Withdrawal completed",
                "Your withdrawal of " + request.getAmount() + " has been sent to your M-Pesa number.");
        return saved;
    }

    /** Transfer failed after funds were already reserved at approval — reverse the debit. */
    @Transactional
    public WithdrawalRequest markFailed(UUID withdrawalRequestId, String reason) {
        WithdrawalRequest request = getById(withdrawalRequestId);
        credit(request.getWallet().getUser().getId(), request.getAmount(), "WITHDRAWAL", request.getId(),
                "Reversal: withdrawal " + request.getId() + " failed (" + reason + ")");
        request.setStatus(WithdrawalStatus.FAILED);
        request.setFailureReason(reason);
        WithdrawalRequest saved = withdrawalRequestRepository.save(request);
        notificationService.notify(
                request.getWallet().getUser().getId(),
                com.eventiq.backend.notification.entity.NotificationType.WITHDRAWAL_FAILED,
                "Withdrawal failed",
                "Your withdrawal of " + request.getAmount() + " could not be completed and has been credited back to your wallet.");
        return saved;
    }

    /** Used by payment/ to fetch an approved withdrawal before triggering the B2C transfer. */
    @Transactional(readOnly = true)
    public WithdrawalRequest getApprovedForProcessing(UUID withdrawalRequestId) {
        WithdrawalRequest request = getById(withdrawalRequestId);
        if (request.getStatus() != WithdrawalStatus.APPROVED) {
            throw new ConflictException("WITHDRAWAL_NOT_APPROVED",
                    "This withdrawal request is " + request.getStatus() + ", not APPROVED");
        }
        return request;
    }

    private WithdrawalRequest getPendingOrThrow(UUID withdrawalRequestId) {
        WithdrawalRequest request = getById(withdrawalRequestId);
        if (request.getStatus() != WithdrawalStatus.PENDING) {
            throw new ConflictException("WITHDRAWAL_NOT_PENDING",
                    "This withdrawal request is " + request.getStatus() + ", not PENDING");
        }
        return request;
    }

    private WithdrawalRequest getById(UUID withdrawalRequestId) {
        return withdrawalRequestRepository.findById(withdrawalRequestId)
                .orElseThrow(() -> ResourceNotFoundException.of("WithdrawalRequest", withdrawalRequestId));
    }

    private int normalizePageSize(Integer requested) {
        if (requested == null || requested <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(requested, MAX_PAGE_SIZE);
    }
}
