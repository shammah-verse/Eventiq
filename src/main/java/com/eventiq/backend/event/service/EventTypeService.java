package com.eventiq.backend.event.service;

import com.eventiq.backend.audit.service.AuditLogService;
import com.eventiq.backend.common.exception.ConflictException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.event.dto.EventTypeUpsertRequest;
import com.eventiq.backend.event.entity.EventType;
import com.eventiq.backend.event.repository.EventTypeRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EventTypeService {

    private static final Logger log = LoggerFactory.getLogger(EventTypeService.class);

    private final EventTypeRepository eventTypeRepository;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public List<EventType> listActive() {
        return eventTypeRepository.findByActiveTrueOrderByNameAsc();
    }

    /**
     * Admin-only category management (Section 2: admin/ owns "category
     * mgmt"; the entity itself lives in event/ since that's what actually
     * references it). Creating a new EventType does NOT automatically give
     * it a CommissionRule — see CommissionRuleService.getActiveForEventType,
     * which throws a clear error if leads are attempted against an event
     * type with no active rule configured yet. That's a deliberate
     * two-step admin workflow (add the category, then price it), not an
     * oversight.
     */
    @Transactional
    public EventType create(EventTypeUpsertRequest request, UUID adminUserId) {
        boolean nameTaken = eventTypeRepository.findByActiveTrueOrderByNameAsc().stream()
                .anyMatch(t -> t.getName().equalsIgnoreCase(request.name()));
        if (nameTaken) {
            throw new ConflictException("EVENT_TYPE_ALREADY_EXISTS", "An active event type with this name already exists");
        }

        EventType eventType = new EventType();
        eventType.setName(request.name());
        eventType.setBaseUnlockPrice(request.baseUnlockPrice());
        eventType.setActive(true);

        EventType saved = eventTypeRepository.save(eventType);
        log.info("Event type {} ({}) created by admin {}", saved.getId(), saved.getName(), adminUserId);

        auditLogService.recordBestEffort(adminUserId, "EVENT_TYPE_CREATED", "EVENT_TYPE", saved.getId(),
                null, java.util.Map.of("name", saved.getName(), "baseUnlockPrice", saved.getBaseUnlockPrice()));

        return saved;
    }

    @Transactional
    public EventType setActive(UUID eventTypeId, boolean active, UUID adminUserId) {
        EventType eventType = eventTypeRepository.findById(eventTypeId)
                .orElseThrow(() -> ResourceNotFoundException.of("EventType", eventTypeId));
        boolean previousActive = eventType.isActive();
        eventType.setActive(active);
        EventType saved = eventTypeRepository.save(eventType);

        auditLogService.recordBestEffort(adminUserId, "EVENT_TYPE_ACTIVE_CHANGED", "EVENT_TYPE", eventTypeId,
                java.util.Map.of("active", previousActive), java.util.Map.of("active", active));

        return saved;
    }
}
