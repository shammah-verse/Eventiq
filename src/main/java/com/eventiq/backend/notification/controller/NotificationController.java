package com.eventiq.backend.notification.controller;

import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.notification.dto.NotificationResponse;
import com.eventiq.backend.notification.entity.Notification;
import com.eventiq.backend.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Notifications", description = "In-app notifications")
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping("/me")
    @Operation(summary = "List the current user's notifications, most recent first")
    public ResponseEntity<CursorPage<NotificationResponse>> listOwn(
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit,
            Authentication authentication) {
        var page = notificationService.listForUser(userId(authentication), cursor, limit);
        var mapped = page.items().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(new CursorPage<>(mapped, page.nextCursor(), page.hasMore()));
    }

    @GetMapping("/me/unread-count")
    @Operation(summary = "Get the current user's unread notification count")
    public ResponseEntity<Map<String, Long>> unreadCount(Authentication authentication) {
        return ResponseEntity.ok(Map.of("unreadCount", notificationService.countUnread(userId(authentication))));
    }

    @PatchMapping("/me/{notificationId}/read")
    @Operation(summary = "Mark one notification as read")
    public ResponseEntity<Void> markRead(@PathVariable UUID notificationId, Authentication authentication) {
        notificationService.markRead(userId(authentication), notificationId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/me/read-all")
    @Operation(summary = "Mark all of the current user's notifications as read")
    public ResponseEntity<Void> markAllRead(Authentication authentication) {
        notificationService.markAllRead(userId(authentication));
        return ResponseEntity.noContent().build();
    }

    private NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(), notification.getType(), notification.getTitle(),
                notification.getBody(), notification.isRead(), notification.getCreatedAt());
    }

    private UUID userId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
