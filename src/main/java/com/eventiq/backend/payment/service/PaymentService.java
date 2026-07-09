package com.eventiq.backend.payment.service;

import com.eventiq.backend.common.exception.ConflictException;
import com.eventiq.backend.payment.entity.PaymentPurpose;
import com.eventiq.backend.payment.entity.PaymentStatus;
import com.eventiq.backend.payment.entity.PaymentTransaction;
import com.eventiq.backend.payment.repository.PaymentTransactionRepository;
import com.eventiq.backend.wallet.entity.WithdrawalRequest;
import com.eventiq.backend.wallet.service.WalletService;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates payment initiation and callback processing. This is the one
 * place in the codebase that turns a raw Daraja webhook into a domain
 * outcome — see {@link PaymentSucceededEvent}/{@link PaymentFailedEvent}'s
 * Javadoc for how that outcome reaches lead/ without a circular dependency,
 * and {@link PaymentTransaction}'s Javadoc for the idempotency guarantee
 * this class relies on.
 */
@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final DarajaClient darajaClient;
    private final WalletService walletService;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Deliberately NOT @Transactional: {@code darajaClient.initiateStkPush}
     * is a network call to Safaricom that can take seconds. Wrapping this
     * method in a transaction would hold a DB connection checked out from
     * the pool for that entire duration — fine at low volume, a real
     * connection-pool exhaustion risk under concurrent unlock attempts. The
     * single {@code save()} below is already transactional on its own via
     * Spring Data JPA's per-repository-method transaction, so no explicit
     * transaction boundary is needed here at all.
     */
    public PaymentTransaction initiateLeadUnlockPayment(UUID leadId, String phone, BigDecimal amount) {
        var stkResult = darajaClient.initiateStkPush(phone, amount, "EVENTIQ-LEAD-" + leadId, "Eventiq lead unlock");

        PaymentTransaction transaction = new PaymentTransaction();
        transaction.setCheckoutRequestId(stkResult.checkoutRequestId());
        transaction.setMerchantRequestId(stkResult.merchantRequestId());
        transaction.setPurpose(PaymentPurpose.LEAD_UNLOCK);
        transaction.setReferenceId(leadId);
        transaction.setAmount(amount);
        transaction.setPhoneNumber(phone);
        transaction.setStatus(PaymentStatus.PENDING);

        return paymentTransactionRepository.save(transaction);
    }

    /** See {@link #initiateLeadUnlockPayment}'s Javadoc — same reasoning, no transaction boundary here. */
    public PaymentTransaction initiateWithdrawalPayout(WithdrawalRequest withdrawal, String phone) {
        var b2cResult = darajaClient.initiateB2c(
                phone, withdrawal.getAmount(), "Eventiq withdrawal payout", "Withdrawal " + withdrawal.getId());

        PaymentTransaction transaction = new PaymentTransaction();
        // B2C doesn't return a CheckoutRequestID the way STK push does — it
        // returns a ConversationID. Stored in the same column since it
        // serves the same purpose (a unique Daraja-issued handle this
        // transaction can be looked up by when the result callback arrives)
        // and the column already has the uniqueness constraint this needs.
        transaction.setCheckoutRequestId(b2cResult.conversationId());
        transaction.setMerchantRequestId(b2cResult.originatorConversationId());
        transaction.setPurpose(PaymentPurpose.WITHDRAWAL);
        transaction.setReferenceId(withdrawal.getId());
        transaction.setAmount(withdrawal.getAmount());
        transaction.setPhoneNumber(phone);
        transaction.setStatus(PaymentStatus.PENDING);

        PaymentTransaction saved = paymentTransactionRepository.save(transaction);
        walletService.markProcessing(withdrawal.getId(), b2cResult.conversationId());
        return saved;
    }

    /**
     * Processes an STK Push result callback. Idempotent: if this
     * checkoutRequestId has already reached a terminal state, the callback
     * is a no-op — Daraja is known to retry webhook delivery, and this must
     * be safe to receive the same payload multiple times without
     * double-crediting anyone.
     */
    @Transactional
    public void handleStkCallback(JsonNode payload) {
        JsonNode stkCallback = payload.path("Body").path("stkCallback");
        String checkoutRequestId = stkCallback.path("CheckoutRequestID").asText();
        int resultCode = stkCallback.path("ResultCode").asInt(-1);
        String resultDesc = stkCallback.path("ResultDesc").asText();

        PaymentTransaction transaction = paymentTransactionRepository.findByCheckoutRequestId(checkoutRequestId)
                .orElseThrow(() -> new ConflictException("UNKNOWN_CHECKOUT_REQUEST",
                        "No payment transaction found for checkoutRequestId " + checkoutRequestId));

        if (transaction.isTerminal()) {
            log.info("Ignoring STK callback for already-terminal transaction {} (status={})",
                    transaction.getId(), transaction.getStatus());
            return;
        }

        transaction.setRawCallback(payload.toString());
        transaction.setUpdatedAt(java.time.Instant.now());

        if (resultCode == 0) {
            String receiptNumber = extractCallbackMetadataValue(stkCallback, "MpesaReceiptNumber");
            transaction.setStatus(PaymentStatus.SUCCESS);
            transaction.setDarajaReceiptNumber(receiptNumber);
            paymentTransactionRepository.save(transaction);

            log.info("STK push succeeded for {} (receipt {})", transaction.getReferenceId(), receiptNumber);
            eventPublisher.publishEvent(new PaymentSucceededEvent(
                    transaction.getPurpose(), transaction.getReferenceId(), transaction.getId(),
                    transaction.getAmount(), receiptNumber));
        } else {
            transaction.setStatus(resultCode == 1032 ? PaymentStatus.CANCELLED : PaymentStatus.FAILED);
            paymentTransactionRepository.save(transaction);

            log.info("STK push failed for {} (code {}: {})", transaction.getReferenceId(), resultCode, resultDesc);
            eventPublisher.publishEvent(new PaymentFailedEvent(
                    transaction.getPurpose(), transaction.getReferenceId(), transaction.getId(), resultDesc));
        }
    }

    /** Processes a B2C result callback — updates the linked WithdrawalRequest via wallet/'s public service. */
    @Transactional
    public void handleB2cResultCallback(JsonNode payload) {
        JsonNode result = payload.path("Result");
        String conversationId = result.path("ConversationID").asText();
        int resultCode = result.path("ResultCode").asInt(-1);
        String resultDesc = result.path("ResultDesc").asText();

        PaymentTransaction transaction = paymentTransactionRepository.findByCheckoutRequestId(conversationId)
                .orElseThrow(() -> new ConflictException("UNKNOWN_CONVERSATION_ID",
                        "No payment transaction found for conversationId " + conversationId));

        if (transaction.isTerminal()) {
            log.info("Ignoring B2C callback for already-terminal transaction {} (status={})",
                    transaction.getId(), transaction.getStatus());
            return;
        }

        transaction.setRawCallback(payload.toString());
        transaction.setUpdatedAt(java.time.Instant.now());

        if (resultCode == 0) {
            transaction.setStatus(PaymentStatus.SUCCESS);
            paymentTransactionRepository.save(transaction);
            walletService.markCompleted(transaction.getReferenceId());
            log.info("B2C payout succeeded for withdrawal {}", transaction.getReferenceId());
        } else {
            transaction.setStatus(PaymentStatus.FAILED);
            paymentTransactionRepository.save(transaction);
            walletService.markFailed(transaction.getReferenceId(), resultDesc);
            log.warn("B2C payout failed for withdrawal {} (code {}: {})", transaction.getReferenceId(), resultCode, resultDesc);
        }
    }

    private String extractCallbackMetadataValue(JsonNode stkCallback, String name) {
        for (JsonNode item : stkCallback.path("CallbackMetadata").path("Item")) {
            if (name.equals(item.path("Name").asText())) {
                return item.path("Value").asText();
            }
        }
        return null;
    }
}
