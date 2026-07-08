-- Eventiq Phase 1 baseline: users, roles, permissions, refresh tokens.
-- Additional domain tables (vendor, event, lead, wallet, ...) land in later
-- phase migrations as those modules are built, per Section 10 of the spec.

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ---------------------------------------------------------------------------
-- users
-- ---------------------------------------------------------------------------
CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email           VARCHAR(255) NOT NULL,
    phone           VARCHAR(32),
    password_hash   VARCHAR(255) NOT NULL,
    status          VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    version         BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DEACTIVATED'))
);

CREATE UNIQUE INDEX uq_users_phone ON users (phone) WHERE phone IS NOT NULL;

-- ---------------------------------------------------------------------------
-- roles / permissions (RBAC)
-- ---------------------------------------------------------------------------
CREATE TABLE roles (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(64) NOT NULL,
    description VARCHAR(255),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_roles_name UNIQUE (name)
);

CREATE TABLE permissions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(96) NOT NULL,
    description VARCHAR(255),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_permissions_name UNIQUE (name)
);

CREATE TABLE role_permissions (
    role_id       UUID NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES permissions (id) ON DELETE CASCADE,

    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE user_roles (
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role_id UUID NOT NULL REFERENCES roles (id) ON DELETE CASCADE,

    PRIMARY KEY (user_id, role_id)
);

CREATE INDEX idx_role_permissions_permission_id ON role_permissions (permission_id);
CREATE INDEX idx_user_roles_role_id ON user_roles (role_id);

-- ---------------------------------------------------------------------------
-- refresh tokens (rotation + revocation support)
-- ---------------------------------------------------------------------------
CREATE TABLE refresh_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash  VARCHAR(255) NOT NULL,
    issued_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked_at  TIMESTAMPTZ,
    replaced_by UUID REFERENCES refresh_tokens (id),
    ip_address  VARCHAR(64),
    user_agent  VARCHAR(255),

    CONSTRAINT uq_refresh_tokens_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);

-- ---------------------------------------------------------------------------
-- audit log (money + admin actions, per Section 3)
-- ---------------------------------------------------------------------------
CREATE TABLE audit_logs (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id     UUID REFERENCES users (id) ON DELETE SET NULL,
    action       VARCHAR(128) NOT NULL,
    target_type  VARCHAR(64) NOT NULL,
    target_id    UUID,
    before_state JSONB,
    after_state  JSONB,
    ip_address   VARCHAR(64),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_audit_logs_actor_id ON audit_logs (actor_id);
CREATE INDEX idx_audit_logs_target ON audit_logs (target_type, target_id);
CREATE INDEX idx_audit_logs_created_at ON audit_logs (created_at);

-- ---------------------------------------------------------------------------
-- seed roles + permissions
-- ---------------------------------------------------------------------------
INSERT INTO roles (name, description) VALUES
    ('SUPER_ADMIN', 'Full platform control'),
    ('ADMIN', 'Operational administration'),
    ('VENDOR', 'Service vendor account'),
    ('REFERRER', 'Submits event leads'),
    ('HOST', 'Event host account');

INSERT INTO permissions (name, description) VALUES
    ('USER_MANAGE', 'Create, suspend, or modify user accounts'),
    ('ROLE_MANAGE', 'Modify role-permission assignments'),
    ('VENDOR_APPROVE', 'Approve or reject vendor verification'),
    ('LEAD_UNLOCK', 'Unlock a lead via payment'),
    ('LEAD_VIEW_ALL', 'View all leads regardless of ownership'),
    ('WALLET_WITHDRAW_APPROVE', 'Approve wallet withdrawal requests'),
    ('WITHDRAWAL_REVIEW', 'Review withdrawal requests for fraud risk'),
    ('DISPUTE_REVIEW', 'Review and resolve disputes'),
    ('AUDIT_VIEW', 'View audit log entries');

-- SUPER_ADMIN gets every permission that exists today.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p WHERE r.name = 'SUPER_ADMIN';

-- ADMIN gets operational permissions, not role management.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN (
    'USER_MANAGE', 'VENDOR_APPROVE', 'LEAD_VIEW_ALL',
    'WALLET_WITHDRAW_APPROVE', 'WITHDRAWAL_REVIEW', 'DISPUTE_REVIEW', 'AUDIT_VIEW'
) WHERE r.name = 'ADMIN';

-- VENDOR can unlock leads.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name = 'LEAD_UNLOCK'
WHERE r.name = 'VENDOR';
