package com.eventiq.backend.lead.service;

import java.util.UUID;

/**
 * Published after a lead unlock finalizes. Exists for the same reason as
 * payment/'s PaymentSucceededEvent (see that class's Javadoc): booking/
 * needs to react to a lead being unlocked (to auto-create a Booking), but
 * lead/ must not depend on booking/ directly — LeadService already depends
 * on booking/'s sibling modules enough; adding a compile-time dependency on
 * booking/ here, combined with booking/'s own need to call back into
 * LeadService.getUnlockParticipants for ownership checks, would create a
 * genuine circular bean dependency that fails at Spring context startup.
 * An event breaks the cycle: lead/ publishes, booking/ listens, and lead/
 * has zero compile-time knowledge booking/ exists.
 */
public record LeadUnlockedEvent(UUID leadUnlockId, UUID vendorUserId, UUID referrerUserId) {
}
