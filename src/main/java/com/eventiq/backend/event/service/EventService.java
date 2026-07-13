package com.eventiq.backend.event.service;

import com.eventiq.backend.common.dto.CursorCodec;
import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.common.exception.BadRequestException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.event.dto.EventCreateRequest;
import com.eventiq.backend.event.entity.Event;
import com.eventiq.backend.event.entity.EventType;
import com.eventiq.backend.event.repository.EventRepository;
import com.eventiq.backend.event.repository.EventTypeRepository;
import com.eventiq.backend.user.entity.User;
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
 * Owns the {@link Event} entity end to end. This is the module other
 * modules (referral/ now; lead/, matching/ in Phase 3) must call through —
 * nothing outside event/ touches {@link EventRepository} directly, per
 * Section 2.
 */
@Service
@RequiredArgsConstructor
public class EventService {

    private static final Logger log = LoggerFactory.getLogger(EventService.class);
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final EventRepository eventRepository;
    private final EventTypeRepository eventTypeRepository;
    private final UserService userService;

    @Transactional
    public Event createEvent(UUID referrerId, EventCreateRequest request) {
        if (request.budgetMin() != null && request.budgetMax() != null
                && request.budgetMin().compareTo(request.budgetMax()) > 0) {
            throw new BadRequestException("INVALID_BUDGET_RANGE", "budgetMin cannot be greater than budgetMax");
        }

        User referrer = userService.getById(referrerId);
        EventType eventType = eventTypeRepository.findById(request.eventTypeId())
                .orElseThrow(() -> ResourceNotFoundException.of("EventType", request.eventTypeId()));
        if (!eventType.isActive()) {
            throw new BadRequestException("EVENT_TYPE_INACTIVE", "This event type is no longer accepting submissions");
        }

        Event event = new Event();
        event.setReferrer(referrer);
        event.setEventType(eventType);
        event.setHostName(request.hostName());
        event.setHostPhone(request.hostPhone());
        event.setHostEmail(request.hostEmail());
        event.setCounty(request.county());
        event.setLatitude(request.latitude());
        event.setLongitude(request.longitude());
        event.setBudgetMin(request.budgetMin());
        event.setBudgetMax(request.budgetMax());
        event.setEventDate(request.eventDate());
        event.setServicesNeeded(request.servicesNeeded().toArray(new String[0]));
        event.setNotes(request.notes());

        Event saved = eventRepository.save(event);
        log.info("Referrer {} submitted event {} ({})", referrerId, saved.getId(), eventType.getName());
        return saved;
    }

    @Transactional(readOnly = true)
    public Event getOwnedByReferrer(UUID eventId, UUID referrerId) {
        return eventRepository.findByIdAndReferrerId(eventId, referrerId)
                .orElseThrow(() -> ResourceNotFoundException.of("Event", eventId));
    }

    /**
     * Plain lookup with no ownership check — for internal system use only
     * (e.g. lead/ opening a Lead for an Event that referral/ already
     * verified the caller owns at creation time). Controllers must never
     * call this directly for a user-facing "get my event" request; use
     * {@link #getOwnedByReferrer} for that.
     */
    @Transactional(readOnly = true)
    public Event getById(UUID eventId) {
        return eventRepository.findById(eventId)
                .orElseThrow(() -> ResourceNotFoundException.of("Event", eventId));
    }

    @Transactional(readOnly = true)
    public CursorPage<Event> listForReferrer(UUID referrerId, String cursor, Integer limit) {
        int pageSize = normalizePageSize(limit);

        CursorCodec.Cursor decoded = cursor != null ? CursorCodec.decode(cursor) : null;
        var pageable = PageRequest.of(0, pageSize + 1);

        List<Event> rows = eventRepository.findByReferrerIdWithCursor(
                referrerId,
                decoded != null ? decoded.createdAt() : null,
                decoded != null ? decoded.id() : null,
                pageable);

        boolean hasMore = rows.size() > pageSize;
        List<Event> page = hasMore ? rows.subList(0, pageSize) : rows;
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
