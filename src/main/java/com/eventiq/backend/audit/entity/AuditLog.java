package com.eventiq.backend.audit.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Maps to the {@code audit_logs} table created back in V1's foundation
 * migration (audit was scoped as part of the auth/rbac schema from the
 * start per Section 3, but this is the first phase that gives it an actual
 * entity and writer service). Rows are append-only — nothing in this
 * codebase ever updates or deletes an AuditLog.
 *
 * {@code beforeState}/{@code afterState} are genuine Java Maps serialized
 * to JSON via Hibernate's {@code @JdbcTypeCode(SqlTypes.JSON)} — unlike
 * {@code PaymentTransaction.rawCallback} (Phase 3), which stores an
 * already-JSON-formatted String and was deliberately switched away from
 * this same annotation to avoid double-encoding it. Here the Java-side
 * value really is a POJO-like structure being serialized for the first
 * time, which is exactly what that mapping is for.
 */
@Entity
@Table(name = "audit_logs")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "action", "targetType", "targetId"})
public class AuditLog {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "action", nullable = false, length = 128)
    private String action;

    @Column(name = "target_type", nullable = false, length = 64)
    private String targetType;

    @Column(name = "target_id")
    private UUID targetId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "before_state", columnDefinition = "jsonb")
    private Map<String, Object> beforeState;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "after_state", columnDefinition = "jsonb")
    private Map<String, Object> afterState;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
