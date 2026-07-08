package com.eventiq.backend.rbac.entity;

/**
 * Mirrors the role names seeded in V1__init_auth_and_rbac.sql. Kept as an
 * enum (rather than scattering string literals like "ADMIN" through
 * controllers and services) so a typo becomes a compile error, not a
 * silent 403 in production.
 */
public enum RoleName {
    SUPER_ADMIN,
    ADMIN,
    VENDOR,
    REFERRER,
    HOST
}
