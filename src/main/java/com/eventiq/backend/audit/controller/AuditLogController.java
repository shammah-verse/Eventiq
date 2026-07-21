package com.eventiq.backend.audit.controller;

import com.eventiq.backend.audit.dto.AuditLogResponse;
import com.eventiq.backend.audit.entity.AuditLog;
import com.eventiq.backend.audit.service.AuditLogService;
import com.eventiq.backend.common.dto.CursorPage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('AUDIT_VIEW')")
@Tag(name = "Audit Logs", description = "Queryable audit trail for money and admin actions")
public class AuditLogController {

    private final AuditLogService auditLogService;

    @GetMapping
    @Operation(summary = "List audit log entries, optionally filtered by target type/id, most recent first")
    public ResponseEntity<CursorPage<AuditLogResponse>> list(
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) UUID targetId,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit) {
        var page = auditLogService.list(targetType, targetId, cursor, limit);
        var mapped = page.items().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(new CursorPage<>(mapped, page.nextCursor(), page.hasMore()));
    }

    private AuditLogResponse toResponse(AuditLog entry) {
        return new AuditLogResponse(
                entry.getId(), entry.getActorId(), entry.getAction(), entry.getTargetType(),
                entry.getTargetId(), entry.getBeforeState(), entry.getAfterState(), entry.getCreatedAt());
    }
}
