package com.eventiq.backend.lead.entity;

/**
 * OPEN → PENDING_PAYMENT → UNLOCKED, with EXPIRED/CANCELLED as terminal
 * off-ramps. See Section 5.1 for the full state machine description this
 * mirrors exactly. Once UNLOCKED, a lead is permanently closed to every
 * other vendor regardless of what happens next — even an approved dispute
 * refunds the vendor's payment, it does not reopen the lead (Section 5.1:
 * "a dispute triggers a refund per Section 5.3, not a re-opening of the
 * lead to other bidders").
 */
public enum LeadStatus {
    OPEN,
    PENDING_PAYMENT,
    UNLOCKED,
    EXPIRED,
    CANCELLED
}
