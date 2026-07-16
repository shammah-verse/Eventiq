package com.eventiq.backend.fraud.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * A rule-based fraud signal against some target entity. This is
 * deliberately advisory, not enforcing — nothing in this codebase lets a
 * FraudFlag automatically block or reverse a real money movement.
 * {@code fraud/} surfaces risk signals for an admin to act on
 * (FRAUD_REVIEW permission); it does not make the decision itself. See
 * FraudCheckService's Javadoc for the reasoning: building genuine
 * auto-decisioning without real fraud signals (device fingerprints, IP
 * reputation, velocity data across many more transactions than this
 * platform has volume for yet) would be theater, not real risk
 * management, and Section 5.4's own guidance for withdrawals — "start with
 * manual admin approval for v1; automate once you've observed real failure
 * patterns" — applies just as much here.
 */
@Entity
@Table(name = "fraud_flags")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "targetType", "ruleCode", "riskScore"})
public class FraudFlag {

    @Id
    @GeneratedValue
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 32)
    private FraudTargetType targetType;

    @Column(name = "target_id", nullable = false)
    private UUID targetId;

    @Column(name = "rule_code", nullable = false, length = 64)
    private String ruleCode;

    /** 0-100; higher is riskier. A rough, relative signal, not a calibrated probability. */
    @Column(name = "risk_score", nullable = false)
    private int riskScore;

    @Column(name = "reason", nullable = false, length = 1000)
    private String reason;

    @Column(name = "reviewed", nullable = false)
    private boolean reviewed = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
