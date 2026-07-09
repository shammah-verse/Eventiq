-- Eventiq Phase 3: the money loop (commission, wallet, payment, lead
-- exclusivity, disputes) plus the PostGIS geo columns matching/ needs.
--
-- Geo strategy: latitude/longitude are stored as plain double columns
-- (mapped normally on the Java entities, no exotic JPA spatial type) and a
-- `geog geography(Point,4326)` column is DERIVED from them via a Postgres
-- GENERATED ALWAYS AS ... STORED column. This means Hibernate never needs
-- to understand PostGIS geometry types at all — every spatial query
-- (ST_DWithin, ST_Distance) is a native SQL query against a DB-maintained
-- column that's always in sync with lat/lng by construction, not by
-- application code remembering to update two places.

CREATE EXTENSION IF NOT EXISTS postgis;

-- ---------------------------------------------------------------------------
-- geo columns on existing Phase 2 tables
-- ---------------------------------------------------------------------------
ALTER TABLE vendor_profiles ADD COLUMN latitude DOUBLE PRECISION;
ALTER TABLE vendor_profiles ADD COLUMN longitude DOUBLE PRECISION;
ALTER TABLE vendor_profiles ADD COLUMN geog geography(Point, 4326)
    GENERATED ALWAYS AS (
        CASE WHEN latitude IS NOT NULL AND longitude IS NOT NULL
             THEN ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography
             ELSE NULL END
    ) STORED;

CREATE INDEX idx_vendor_profiles_geog ON vendor_profiles USING GIST (geog);

ALTER TABLE events ADD COLUMN latitude DOUBLE PRECISION;
ALTER TABLE events ADD COLUMN longitude DOUBLE PRECISION;
ALTER TABLE events ADD COLUMN geog geography(Point, 4326)
    GENERATED ALWAYS AS (
        CASE WHEN latitude IS NOT NULL AND longitude IS NOT NULL
             THEN ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography
             ELSE NULL END
    ) STORED;

CREATE INDEX idx_events_geog ON events USING GIST (geog);

-- ---------------------------------------------------------------------------
-- commission (versioned, never edited in place — see CommissionRule Javadoc)
-- ---------------------------------------------------------------------------
CREATE TABLE commission_rules (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_type_id   UUID NOT NULL REFERENCES event_types (id),
    unlock_price    NUMERIC(12, 2) NOT NULL,
    referrer_share  NUMERIC(12, 2) NOT NULL,
    platform_share  NUMERIC(12, 2) NOT NULL,
    effective_from  TIMESTAMPTZ NOT NULL DEFAULT now(),
    active          BOOLEAN NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT ck_commission_rules_shares_sum_to_price CHECK (referrer_share + platform_share = unlock_price),
    CONSTRAINT ck_commission_rules_nonnegative CHECK (unlock_price >= 0 AND referrer_share >= 0 AND platform_share >= 0)
);

CREATE INDEX idx_commission_rules_event_type_active ON commission_rules (event_type_id, active);

-- Only one active rule per event type at a time — activating a new rule
-- must deactivate the old one first (enforced in CommissionRuleService, not
-- just here, but the partial unique index is a hard backstop against a bug
-- ever leaving two rules simultaneously active for the same event type).
CREATE UNIQUE INDEX uq_commission_rules_one_active_per_event_type
    ON commission_rules (event_type_id) WHERE active = true;

-- ---------------------------------------------------------------------------
-- wallet
-- ---------------------------------------------------------------------------
CREATE TABLE wallets (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    balance     NUMERIC(14, 2) NOT NULL DEFAULT 0,
    currency    CHAR(3) NOT NULL DEFAULT 'KES',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    version     BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_wallets_user_id UNIQUE (user_id),
    CONSTRAINT ck_wallets_balance_nonnegative CHECK (balance >= 0)
);

CREATE TABLE wallet_transactions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    wallet_id       UUID NOT NULL REFERENCES wallets (id) ON DELETE CASCADE,
    type            VARCHAR(16) NOT NULL,
    amount          NUMERIC(14, 2) NOT NULL,
    reference_type  VARCHAR(64) NOT NULL,
    reference_id    UUID NOT NULL,
    description     VARCHAR(500),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT ck_wallet_transactions_type CHECK (type IN ('CREDIT', 'DEBIT', 'WITHDRAWAL', 'REFUND_REVERSAL')),
    CONSTRAINT ck_wallet_transactions_amount_positive CHECK (amount > 0),
    -- Defense-in-depth idempotency guard: the same (reference_type,
    -- reference_id, type) can never be written twice, so even a bug that
    -- retries a credit/debit operation can't double-apply it.
    CONSTRAINT uq_wallet_transactions_reference UNIQUE (reference_type, reference_id, type)
);

CREATE INDEX idx_wallet_transactions_wallet_id ON wallet_transactions (wallet_id);
CREATE INDEX idx_wallet_transactions_reference ON wallet_transactions (reference_type, reference_id);

CREATE TABLE withdrawal_requests (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    wallet_id               UUID NOT NULL REFERENCES wallets (id) ON DELETE CASCADE,
    amount                  NUMERIC(14, 2) NOT NULL,
    phone_number            VARCHAR(32) NOT NULL,
    status                  VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    method                  VARCHAR(16) NOT NULL DEFAULT 'MPESA',
    requested_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at            TIMESTAMPTZ,
    processed_by            UUID REFERENCES users (id),
    daraja_conversation_id  VARCHAR(64),
    failure_reason          VARCHAR(1000),

    CONSTRAINT ck_withdrawal_requests_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_withdrawal_requests_status
        CHECK (status IN ('PENDING', 'APPROVED', 'PROCESSING', 'COMPLETED', 'REJECTED', 'FAILED'))
);

CREATE INDEX idx_withdrawal_requests_wallet_id ON withdrawal_requests (wallet_id);
CREATE INDEX idx_withdrawal_requests_status ON withdrawal_requests (status);

-- ---------------------------------------------------------------------------
-- payment (Daraja tracking — the idempotency backstop for callbacks)
-- ---------------------------------------------------------------------------
CREATE TABLE payment_transactions (
    id                       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    checkout_request_id     VARCHAR(64) NOT NULL,
    merchant_request_id     VARCHAR(64),
    purpose                 VARCHAR(32) NOT NULL,
    reference_id             UUID NOT NULL,
    amount                   NUMERIC(14, 2) NOT NULL,
    phone_number             VARCHAR(32) NOT NULL,
    status                   VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    daraja_receipt_number   VARCHAR(64),
    raw_callback             JSONB,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_payment_transactions_checkout_request_id UNIQUE (checkout_request_id),
    CONSTRAINT ck_payment_transactions_purpose CHECK (purpose IN ('LEAD_UNLOCK', 'WITHDRAWAL')),
    CONSTRAINT ck_payment_transactions_status CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED', 'CANCELLED'))
);

-- The actual idempotency backstop Section 5.4 requires: the same M-Pesa
-- receipt can never be recorded as SUCCESS twice, even if Daraja retries
-- the webhook. Partial index (only when non-null) since PENDING/FAILED rows
-- have no receipt yet.
CREATE UNIQUE INDEX uq_payment_transactions_receipt
    ON payment_transactions (daraja_receipt_number) WHERE daraja_receipt_number IS NOT NULL;

CREATE INDEX idx_payment_transactions_reference ON payment_transactions (purpose, reference_id);

-- ---------------------------------------------------------------------------
-- lead exclusivity (Section 5.1 — the highest-risk part of the system)
-- ---------------------------------------------------------------------------
CREATE TABLE leads (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id              UUID NOT NULL REFERENCES events (id) ON DELETE CASCADE,
    commission_rule_id    UUID NOT NULL REFERENCES commission_rules (id),
    unlock_price_snapshot NUMERIC(12, 2) NOT NULL,
    status                VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    locked_vendor_id      UUID REFERENCES vendor_profiles (id),
    locked_at             TIMESTAMPTZ,
    payment_lock_expires_at TIMESTAMPTZ,
    unlocked_at           TIMESTAMPTZ,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    version               BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_leads_event_id UNIQUE (event_id),
    CONSTRAINT ck_leads_status CHECK (status IN ('OPEN', 'PENDING_PAYMENT', 'UNLOCKED', 'EXPIRED', 'CANCELLED'))
);

CREATE INDEX idx_leads_status ON leads (status);
CREATE INDEX idx_leads_locked_vendor_id ON leads (locked_vendor_id);
-- Used by the reaper job to find stuck PENDING_PAYMENT locks cheaply.
CREATE INDEX idx_leads_payment_lock_expires_at ON leads (payment_lock_expires_at) WHERE status = 'PENDING_PAYMENT';

CREATE TABLE lead_unlocks (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lead_id                 UUID NOT NULL REFERENCES leads (id) ON DELETE CASCADE,
    vendor_id               UUID NOT NULL REFERENCES vendor_profiles (id),
    payment_transaction_id  UUID NOT NULL REFERENCES payment_transactions (id),
    paid_amount             NUMERIC(12, 2) NOT NULL,
    unlocked_at             TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_lead_unlocks_lead_id UNIQUE (lead_id)
);

CREATE INDEX idx_lead_unlocks_vendor_id ON lead_unlocks (vendor_id);

-- ---------------------------------------------------------------------------
-- disputes / refunds (Section 5.3)
-- ---------------------------------------------------------------------------
CREATE TABLE lead_disputes (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lead_unlock_id    UUID NOT NULL REFERENCES lead_unlocks (id) ON DELETE CASCADE,
    vendor_id         UUID NOT NULL REFERENCES vendor_profiles (id),
    reason_code       VARCHAR(64) NOT NULL,
    evidence_notes    TEXT,
    status            VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    resolution_note   VARCHAR(1000),
    resolved_by       UUID REFERENCES users (id),
    resolved_at       TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_lead_disputes_lead_unlock_id UNIQUE (lead_unlock_id),
    CONSTRAINT ck_lead_disputes_reason_code
        CHECK (reason_code IN ('HOST_UNREACHABLE', 'EVENT_MISREPRESENTED', 'DUPLICATE_OR_FAKE_EVENT')),
    CONSTRAINT ck_lead_disputes_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE INDEX idx_lead_disputes_vendor_id ON lead_disputes (vendor_id);
CREATE INDEX idx_lead_disputes_status ON lead_disputes (status);

-- ---------------------------------------------------------------------------
-- new permission this phase introduces
-- ---------------------------------------------------------------------------
INSERT INTO permissions (name, description) VALUES
    ('COMMISSION_MANAGE', 'Create and activate commission rules');

-- SUPER_ADMIN already has every permission via the CROSS JOIN in V1's seed,
-- which covers any permission added later too only if re-run — it isn't,
-- so grant explicitly here. ADMIN's WALLET_WITHDRAW_APPROVE /
-- WITHDRAWAL_REVIEW / DISPUTE_REVIEW were already granted in V1 and are not
-- repeated here.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.name = 'SUPER_ADMIN' AND p.name = 'COMMISSION_MANAGE';

-- ---------------------------------------------------------------------------
-- sample commission rules (Section 9), one per seeded event type
-- ---------------------------------------------------------------------------
INSERT INTO commission_rules (event_type_id, unlock_price, referrer_share, platform_share)
SELECT id, base_unlock_price, ROUND(base_unlock_price * 0.6, 2), base_unlock_price - ROUND(base_unlock_price * 0.6, 2)
FROM event_types;
