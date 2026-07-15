-- Eventiq Phase 5: platform operations — fraud flags, vendor subscriptions,
-- and the permissions admin/'s new capabilities need. audit_logs already
-- exists (created in V1 as part of the auth/rbac foundation, but never
-- given a Java entity/service until this phase — see audit/).

-- ---------------------------------------------------------------------------
-- fraud
-- ---------------------------------------------------------------------------
CREATE TABLE fraud_flags (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    target_type   VARCHAR(32) NOT NULL,
    target_id     UUID NOT NULL,
    rule_code     VARCHAR(64) NOT NULL,
    risk_score    INTEGER NOT NULL,
    reason        VARCHAR(1000) NOT NULL,
    reviewed      BOOLEAN NOT NULL DEFAULT false,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT ck_fraud_flags_target_type CHECK (target_type IN ('EVENT', 'LEAD', 'WITHDRAWAL', 'DISPUTE', 'MESSAGE')),
    CONSTRAINT ck_fraud_flags_risk_score CHECK (risk_score BETWEEN 0 AND 100)
);

CREATE INDEX idx_fraud_flags_target ON fraud_flags (target_type, target_id);
CREATE INDEX idx_fraud_flags_unreviewed ON fraud_flags (reviewed) WHERE reviewed = false;

-- ---------------------------------------------------------------------------
-- subscription
-- ---------------------------------------------------------------------------
CREATE TABLE vendor_subscriptions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vendor_id       UUID NOT NULL REFERENCES vendor_profiles (id) ON DELETE CASCADE,
    tier            VARCHAR(24) NOT NULL DEFAULT 'FREE',
    billing_cycle   VARCHAR(16),
    status          VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    started_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    renews_at       TIMESTAMPTZ,
    cancelled_at    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    version         BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_vendor_subscriptions_vendor_id UNIQUE (vendor_id),
    CONSTRAINT ck_vendor_subscriptions_tier CHECK (tier IN ('FREE', 'BASIC', 'PREMIUM')),
    CONSTRAINT ck_vendor_subscriptions_billing_cycle CHECK (billing_cycle IS NULL OR billing_cycle IN ('MONTHLY', 'ANNUAL')),
    CONSTRAINT ck_vendor_subscriptions_status CHECK (status IN ('ACTIVE', 'EXPIRED', 'CANCELLED'))
);

CREATE INDEX idx_vendor_subscriptions_renews_at ON vendor_subscriptions (renews_at) WHERE status = 'ACTIVE';

-- ---------------------------------------------------------------------------
-- new permissions this phase introduces
-- ---------------------------------------------------------------------------
INSERT INTO permissions (name, description) VALUES
    ('CATALOG_MANAGE', 'Create and update event type categories'),
    ('FRAUD_REVIEW', 'View and mark fraud flags as reviewed'),
    ('SUBSCRIPTION_MANAGE', 'Administer vendor subscription tiers on behalf of a vendor');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.name = 'SUPER_ADMIN' AND p.name IN ('CATALOG_MANAGE', 'FRAUD_REVIEW', 'SUBSCRIPTION_MANAGE');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name IN ('CATALOG_MANAGE', 'FRAUD_REVIEW')
WHERE r.name = 'ADMIN';
