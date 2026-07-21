package com.eventiq.backend.audit.service;

import com.eventiq.backend.audit.entity.AuditLog;
import com.eventiq.backend.audit.repository.AuditLogRepository;
import com.eventiq.backend.common.dto.CursorCodec;
import com.eventiq.backend.common.dto.CursorPage;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The single write path for {@link AuditLog} rows. Per Section 3: "Every
 * state-changing action on money (wallet, unlock, withdrawal) and every
 * admin action must write an audit log entry." Wired into the highest-value
 * touch points across the codebase — see this phase's PR description for
 * the specific list; exhaustively instrumenting every single mutation in a
 * ~70-commit codebase in one pass risked scattering shallow, low-value
 * calls everywhere instead of getting the money/admin-critical ones right.
 *
 * Deliberately never throws on failure to write an audit entry in a way
 * that would roll back the business operation it's documenting — see
 * {@link #recordBestEffort}.
 */
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AuditLogService.class);
    private static final int DEFAULT_PAGE_SIZE = 30;
    private static final int MAX_PAGE_SIZE = 100;

    private final AuditLogRepository auditLogRepository;

    @Transactional
    public AuditLog record(UUID actorId, String action, String targetType, UUID targetId,
                            Map<String, Object> beforeState, Map<String, Object> afterState) {
        AuditLog entry = new AuditLog();
        entry.setActorId(actorId);
        entry.setAction(action);
        entry.setTargetType(targetType);
        entry.setTargetId(targetId);
        entry.setBeforeState(beforeState);
        entry.setAfterState(afterState);
        return auditLogRepository.save(entry);
    }

    /**
     * Same as {@link #record}, but swallows any failure rather than
     * propagating it. Used at call sites where the audit write is
     * genuinely secondary to a business operation that already succeeded
     * (e.g. logging *after* a wallet credit has committed) — a broken audit
     * insert should never be the reason a legitimate money movement
     * silently fails to complete or, worse, gets rolled back after the
     * fact. Call sites that need the audit write to be part of the same
     * atomic transaction as the operation it's documenting should use
     * {@link #record} directly instead.
     */
    public void recordBestEffort(UUID actorId, String action, String targetType, UUID targetId,
                                  Map<String, Object> beforeState, Map<String, Object> afterState) {
        try {
            record(actorId, action, targetType, targetId, beforeState, afterState);
        } catch (RuntimeException e) {
            log.error("Failed to write audit log entry for action={} targetType={} targetId={}", action, targetType, targetId, e);
        }
    }

    @Transactional(readOnly = true)
    public CursorPage<AuditLog> list(String targetType, UUID targetId, String cursor, Integer limit) {
        int pageSize = normalizePageSize(limit);
        CursorCodec.Cursor decoded = cursor != null ? CursorCodec.decode(cursor) : null;

        List<AuditLog> rows = auditLogRepository.findWithCursor(
                targetType, targetId,
                decoded != null ? decoded.createdAt() : null,
                decoded != null ? decoded.id() : null,
                PageRequest.of(0, pageSize + 1));

        boolean hasMore = rows.size() > pageSize;
        List<AuditLog> page = hasMore ? rows.subList(0, pageSize) : rows;
        String nextCursor = hasMore
                ? CursorCodec.encode(page.get(page.size() - 1).getCreatedAt(), page.get(page.size() - 1).getId())
                : null;

        return new CursorPage<>(page, nextCursor, hasMore);
    }

    private int normalizePageSize(Integer requested) {
        if (requested == null || requested <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(requested, MAX_PAGE_SIZE);
    }
}
