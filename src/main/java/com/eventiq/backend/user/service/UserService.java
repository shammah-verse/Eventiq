package com.eventiq.backend.user.service;

import com.eventiq.backend.audit.service.AuditLogService;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.user.entity.User;
import com.eventiq.backend.user.entity.UserStatus;
import com.eventiq.backend.user.repository.UserRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public User getById(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> ResourceNotFoundException.of("User", userId));
    }

    @Transactional(readOnly = true)
    public long countByStatus(UserStatus status) {
        return userRepository.countByStatus(status);
    }

    /**
     * Admin-only account status change (USER_MANAGE permission — seeded
     * since Phase 1's foundation migration but unused by any endpoint until
     * this phase's admin/ module). Deliberately does not allow an admin to
     * set their own status here or touch role assignments — this is
     * intentionally narrow (active/suspend/deactivate only), not a general
     * user-editing endpoint.
     */
    @Transactional
    public User setStatus(UUID userId, UserStatus status, UUID adminUserId) {
        User user = getById(userId);
        UserStatus previousStatus = user.getStatus();
        user.setStatus(status);
        User saved = userRepository.save(user);
        log.info("User {} status changed {} -> {} by admin {}", userId, previousStatus, status, adminUserId);

        auditLogService.recordBestEffort(adminUserId, "USER_STATUS_CHANGED", "USER", userId,
                java.util.Map.of("status", previousStatus.name()), java.util.Map.of("status", status.name()));

        return saved;
    }
}
