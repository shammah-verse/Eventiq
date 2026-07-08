package com.eventiq.backend.rbac.entity;

/**
 * Mirrors the permission names seeded in V1__init_auth_and_rbac.sql.
 * New permissions introduced by later phases (e.g. lead/, wallet/, dispute/)
 * should be added here and to a corresponding Flyway migration together,
 * not left as ad-hoc strings in @PreAuthorize expressions.
 */
public enum PermissionName {
    USER_MANAGE,
    ROLE_MANAGE,
    VENDOR_APPROVE,
    LEAD_UNLOCK,
    LEAD_VIEW_ALL,
    WALLET_WITHDRAW_APPROVE,
    WITHDRAWAL_REVIEW,
    DISPUTE_REVIEW,
    AUDIT_VIEW
}
