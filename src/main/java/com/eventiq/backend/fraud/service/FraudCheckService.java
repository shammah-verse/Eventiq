package com.eventiq.backend.fraud.service;

import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.fraud.entity.FraudFlag;
import com.eventiq.backend.fraud.entity.FraudTargetType;
import com.eventiq.backend.fraud.repository.FraudFlagRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * See {@link com.eventiq.backend.fraud.entity.FraudFlag}'s Javadoc for why
 * this is advisory (flags for admin review) rather than an enforcement
 * layer. {@link #flag} is the generic entry point any module can call
 * (messaging/'s blocked-message logging is the first real caller — see
 * Section 6: "Log flagged attempts for the fraud module"); the
 * {@code assess*} methods are this module's own rule evaluations, called
 * by the module that owns the thing being assessed (e.g. wallet/ calls
 * {@link #assessWithdrawalRisk} before approving a withdrawal).
 */
@Service
@RequiredArgsConstructor
public class FraudCheckService {

    private static final Logger log = LoggerFactory.getLogger(FraudCheckService.class);

    /** A withdrawal larger than this, with no prior completed withdrawal history, gets flagged for a closer look. */
    private static final BigDecimal LARGE_FIRST_WITHDRAWAL_THRESHOLD = BigDecimal.valueOf(50_000);
    /** More than this many withdrawal requests from the same wallet in 24h is unusual velocity. */
    private static final int RAPID_WITHDRAWAL_COUNT_THRESHOLD = 3;

    private final FraudFlagRepository fraudFlagRepository;

    @Transactional
    public FraudFlag flag(FraudTargetType targetType, UUID targetId, String ruleCode, int riskScore, String reason) {
        FraudFlag flag = new FraudFlag();
        flag.setTargetType(targetType);
        flag.setTargetId(targetId);
        flag.setRuleCode(ruleCode);
        flag.setRiskScore(Math.max(0, Math.min(100, riskScore)));
        flag.setReason(reason);

        FraudFlag saved = fraudFlagRepository.save(flag);
        log.info("Fraud flag {} raised: {} on {} {} (risk={})", saved.getId(), ruleCode, targetType, targetId, riskScore);
        return saved;
    }

    /**
     * Rule-based withdrawal risk check. Deliberately simple — two rules:
     * an unusually large first-ever withdrawal, and unusually rapid
     * repeated withdrawal requests. Both are exactly the kind of coarse
     * heuristic that's genuinely useful with limited historical data and
     * honest about not being a real ML risk model.
     */
    @Transactional
    public void assessWithdrawalRisk(UUID withdrawalRequestId, UUID walletId, BigDecimal amount,
                                      int priorCompletedWithdrawalCount, int requestsInLast24h) {
        if (priorCompletedWithdrawalCount == 0 && amount.compareTo(LARGE_FIRST_WITHDRAWAL_THRESHOLD) > 0) {
            flag(FraudTargetType.WITHDRAWAL, withdrawalRequestId, "LARGE_FIRST_WITHDRAWAL", 60,
                    "First withdrawal for this wallet is unusually large (" + amount + ")");
        }
        if (requestsInLast24h > RAPID_WITHDRAWAL_COUNT_THRESHOLD) {
            flag(FraudTargetType.WITHDRAWAL, withdrawalRequestId, "RAPID_WITHDRAWAL_REQUESTS", 50,
                    requestsInLast24h + " withdrawal requests from wallet " + walletId + " in the last 24 hours");
        }
    }

    @Transactional(readOnly = true)
    public List<FraudFlag> listUnreviewed() {
        return fraudFlagRepository.findByReviewedFalseOrderByCreatedAtAsc();
    }

    @Transactional(readOnly = true)
    public List<FraudFlag> listForTarget(FraudTargetType targetType, UUID targetId) {
        return fraudFlagRepository.findByTargetTypeAndTargetIdOrderByCreatedAtDesc(targetType, targetId);
    }

    @Transactional
    public FraudFlag markReviewed(UUID flagId) {
        FraudFlag flag = fraudFlagRepository.findById(flagId)
                .orElseThrow(() -> ResourceNotFoundException.of("FraudFlag", flagId));
        flag.setReviewed(true);
        return fraudFlagRepository.save(flag);
    }
}
