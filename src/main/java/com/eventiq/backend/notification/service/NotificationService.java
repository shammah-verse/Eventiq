package com.eventiq.backend.notification.service;

import com.eventiq.backend.common.dto.CursorCodec;
import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.notification.entity.Notification;
import com.eventiq.backend.notification.entity.NotificationType;
import com.eventiq.backend.notification.repository.NotificationRepository;
import com.eventiq.backend.user.service.UserService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The single entry point other modules call to notify a user
 * ({@link #notify}) — lead/, wallet/, and messaging/ all call through this
 * rather than writing to a notifications table themselves, keeping the
 * "how a notification gets created" concern in one place even though only
 * the in-app channel is implemented today (see Notification entity's
 * Javadoc).
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final int DEFAULT_PAGE_SIZE = 30;
    private static final int MAX_PAGE_SIZE = 100;

    private final NotificationRepository notificationRepository;
    private final UserService userService;

    @Transactional
    public Notification notify(UUID userId, NotificationType type, String title, String body) {
        Notification notification = new Notification();
        notification.setUser(userService.getById(userId));
        notification.setType(type.name());
        notification.setTitle(title);
        notification.setBody(body);

        Notification saved = notificationRepository.save(notification);
        log.debug("Notification {} ({}) created for user {}", saved.getId(), type, userId);
        return saved;
    }

    @Transactional
    public void markRead(UUID userId, UUID notificationId) {
        Notification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> ResourceNotFoundException.of("Notification", notificationId));
        notification.setRead(true);
        notificationRepository.save(notification);
    }

    @Transactional
    public int markAllRead(UUID userId) {
        return notificationRepository.markAllRead(userId);
    }

    @Transactional(readOnly = true)
    public long countUnread(UUID userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    @Transactional(readOnly = true)
    public CursorPage<Notification> listForUser(UUID userId, String cursor, Integer limit) {
        int pageSize = normalizePageSize(limit);
        CursorCodec.Cursor decoded = cursor != null ? CursorCodec.decode(cursor) : null;

        List<Notification> rows = notificationRepository.findByUserIdWithCursor(
                userId,
                decoded != null ? decoded.createdAt() : null,
                decoded != null ? decoded.id() : null,
                PageRequest.of(0, pageSize + 1));

        boolean hasMore = rows.size() > pageSize;
        List<Notification> page = hasMore ? rows.subList(0, pageSize) : rows;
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
