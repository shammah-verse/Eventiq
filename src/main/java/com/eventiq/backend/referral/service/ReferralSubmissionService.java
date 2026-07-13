package com.eventiq.backend.referral.service;

import com.eventiq.backend.event.dto.EventCreateRequest;
import com.eventiq.backend.event.entity.Event;
import com.eventiq.backend.event.service.EventService;
import com.eventiq.backend.lead.service.LeadService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Wraps "create the event" and "open its lead" in a single transaction.
 * Without this, ReferralController calling event/'s and lead/'s services
 * as two independent calls would leave a real gap: if lead creation fails
 * (e.g. an admin added a new EventType but never configured a
 * CommissionRule for it — see CommissionRuleService.getActiveForEventType),
 * the Event would already be committed with no Lead ever created for it,
 * silently swallowing the referrer's submission. This service is the one
 * place that orchestrates both calls atomically — referral/'s only
 * repository-adjacent logic, and even this doesn't touch a repository
 * directly, only event/'s and lead/'s public services.
 */
@Service
@RequiredArgsConstructor
public class ReferralSubmissionService {

    private final EventService eventService;
    private final LeadService leadService;

    @Transactional
    public Event submit(UUID referrerId, EventCreateRequest request) {
        Event event = eventService.createEvent(referrerId, request);
        leadService.createFromEvent(event.getId());
        return event;
    }
}
