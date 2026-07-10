package com.eventiq.backend.referral.controller;

import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.event.dto.EventCreateRequest;
import com.eventiq.backend.event.dto.EventResponse;
import com.eventiq.backend.event.mapper.EventMapper;
import com.eventiq.backend.event.service.EventService;
import com.eventiq.backend.referral.service.ReferralSubmissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Referrer-facing surface over the event module. Deliberately thin: every
 * method delegates to {@link EventService}'s public interface rather than
 * touching event/'s repository or entity persistence directly, per Section
 * 2's module boundary rule. This controller owns nothing of its own except
 * routing and the referrer-specific view (full contact details, since the
 * caller here is always the event's owner).
 */
@RestController
@RequestMapping("/api/v1/referrals")
@RequiredArgsConstructor
@PreAuthorize("hasRole('REFERRER')")
@Tag(name = "Referrals", description = "Referrer submission and tracking of event leads")
public class ReferralController {

    private final EventService eventService;
    private final EventMapper eventMapper;
    private final ReferralSubmissionService referralSubmissionService;

    @PostMapping
    @Operation(summary = "Submit a new event lead as a referrer")
    public ResponseEntity<EventResponse> submit(
            @Valid @RequestBody EventCreateRequest request, Authentication authentication) {
        var event = referralSubmissionService.submit(userId(authentication), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(eventMapper.toResponse(event));
    }

    @GetMapping("/mine")
    @Operation(summary = "List the current referrer's submitted leads, most recent first")
    public ResponseEntity<CursorPage<EventResponse>> listMine(
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit,
            Authentication authentication) {
        var page = eventService.listForReferrer(userId(authentication), cursor, limit);
        var mapped = page.items().stream().map(eventMapper::toResponse).toList();
        return ResponseEntity.ok(new CursorPage<>(mapped, page.nextCursor(), page.hasMore()));
    }

    @GetMapping("/{eventId}")
    @Operation(summary = "Get one of the current referrer's submitted leads")
    public ResponseEntity<EventResponse> getMine(@PathVariable UUID eventId, Authentication authentication) {
        var event = eventService.getOwnedByReferrer(eventId, userId(authentication));
        return ResponseEntity.ok(eventMapper.toResponse(event));
    }

    private UUID userId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
