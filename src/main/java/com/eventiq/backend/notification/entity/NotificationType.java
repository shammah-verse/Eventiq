package com.eventiq.backend.notification.entity;

/**
 * Kept as a plain string column in the DB (not a DB-level CHECK-constrained
 * enum) so new types can be added by future modules without a migration —
 * this enum is the compile-time-safe list callers use, not a hard schema
 * boundary.
 */
public enum NotificationType {
    LEAD_UNLOCKED_WALLET_CREDITED,
    CONTACT_DETAILS_UNLOCKED,
    WITHDRAWAL_APPROVED,
    WITHDRAWAL_COMPLETED,
    WITHDRAWAL_FAILED,
    DISPUTE_APPROVED,
    DISPUTE_REJECTED,
    NEW_MESSAGE
}
