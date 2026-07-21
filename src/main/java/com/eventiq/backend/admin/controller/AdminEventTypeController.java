package com.eventiq.backend.admin.controller;

import com.eventiq.backend.admin.dto.EventTypeResponse;
import com.eventiq.backend.event.dto.EventTypeUpsertRequest;
import com.eventiq.backend.event.entity.EventType;
import com.eventiq.backend.event.service.EventTypeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The "category mgmt" piece of Section 2's admin/ description. Calls
 * through event/'s EventTypeService rather than owning EventType itself —
 * the entity stays in event/ (that's what actually references it via
 * commission_rules and events), admin/ just adds the admin-only write
 * surface on top.
 */
@RestController
@RequestMapping("/api/v1/admin/event-types")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('CATALOG_MANAGE')")
@Tag(name = "Admin: Event Types", description = "Category management for event types")
public class AdminEventTypeController {

    private final EventTypeService eventTypeService;

    @PostMapping
    @Operation(summary = "Create a new event type category")
    public ResponseEntity<EventTypeResponse> create(
            @Valid @RequestBody EventTypeUpsertRequest request, Authentication authentication) {
        EventType eventType = eventTypeService.create(request, (UUID) authentication.getPrincipal());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(eventType));
    }

    @PatchMapping("/{eventTypeId}/deactivate")
    @Operation(summary = "Deactivate an event type (stops new leads from being submitted against it)")
    public ResponseEntity<EventTypeResponse> deactivate(@PathVariable UUID eventTypeId, Authentication authentication) {
        var eventType = eventTypeService.setActive(eventTypeId, false, (UUID) authentication.getPrincipal());
        return ResponseEntity.ok(toResponse(eventType));
    }

    @PatchMapping("/{eventTypeId}/activate")
    @Operation(summary = "Reactivate a previously deactivated event type")
    public ResponseEntity<EventTypeResponse> activate(@PathVariable UUID eventTypeId, Authentication authentication) {
        var eventType = eventTypeService.setActive(eventTypeId, true, (UUID) authentication.getPrincipal());
        return ResponseEntity.ok(toResponse(eventType));
    }

    private EventTypeResponse toResponse(EventType eventType) {
        return new EventTypeResponse(eventType.getId(), eventType.getName(), eventType.getBaseUnlockPrice(), eventType.isActive());
    }
}
