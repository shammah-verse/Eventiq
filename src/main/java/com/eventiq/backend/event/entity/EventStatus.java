package com.eventiq.backend.event.entity;

/**
 * OPEN: newly submitted, visible to matching/lead flows once those exist (Phase 3).
 * MATCHED: a lead unlock has occurred for this event (set by lead/ in Phase 3).
 * CLOSED: fulfilled or expired with no unlock.
 * CANCELLED: withdrawn by the referrer or removed by an admin.
 */
public enum EventStatus {
    OPEN,
    MATCHED,
    CLOSED,
    CANCELLED
}
