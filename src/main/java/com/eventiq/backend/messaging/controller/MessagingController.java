package com.eventiq.backend.messaging.controller;

import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.messaging.dto.ConversationResponse;
import com.eventiq.backend.messaging.dto.MessageResponse;
import com.eventiq.backend.messaging.dto.MessageSendRequest;
import com.eventiq.backend.messaging.entity.Conversation;
import com.eventiq.backend.messaging.entity.Message;
import com.eventiq.backend.messaging.service.MessagingService;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Messaging", description = "Lead-scoped conversations between referrers and vendors")
public class MessagingController {

    private final MessagingService messagingService;

    @PostMapping("/api/v1/leads/{leadId}/conversations")
    @PreAuthorize("hasRole('VENDOR')")
    @Operation(summary = "Start (or resume) a conversation with the referrer about a lead")
    public ResponseEntity<ConversationResponse> startConversation(@PathVariable UUID leadId, Authentication authentication) {
        var conversation = messagingService.startOrGetConversation(leadId, userId(authentication));
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(conversation));
    }

    @GetMapping("/api/v1/conversations")
    @Operation(summary = "List the current user's conversations")
    public ResponseEntity<List<ConversationResponse>> listOwn(Authentication authentication) {
        var conversations = messagingService.listOwn(userId(authentication)).stream().map(this::toResponse).toList();
        return ResponseEntity.ok(conversations);
    }

    @PostMapping("/api/v1/conversations/{conversationId}/messages")
    @Operation(summary = "Send a message — blocked if it appears to contain contact details before the lead is unlocked")
    public ResponseEntity<MessageResponse> sendMessage(
            @PathVariable UUID conversationId, @Valid @RequestBody MessageSendRequest request, Authentication authentication) {
        var message = messagingService.sendMessage(conversationId, userId(authentication), request.content());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(message));
    }

    @GetMapping("/api/v1/conversations/{conversationId}/messages")
    @Operation(summary = "List messages in a conversation, most recent first")
    public ResponseEntity<CursorPage<MessageResponse>> listMessages(
            @PathVariable UUID conversationId,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit,
            Authentication authentication) {
        var page = messagingService.listMessages(conversationId, userId(authentication), cursor, limit);
        var mapped = page.items().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(new CursorPage<>(mapped, page.nextCursor(), page.hasMore()));
    }

    private ConversationResponse toResponse(Conversation conversation) {
        return new ConversationResponse(
                conversation.getId(), conversation.getLead().getId(),
                conversation.getReferrer().getId(), conversation.getVendorUser().getId(), conversation.getCreatedAt());
    }

    private MessageResponse toResponse(Message message) {
        return new MessageResponse(message.getId(), message.getSender().getId(), message.getContent(), message.getCreatedAt());
    }

    private UUID userId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
