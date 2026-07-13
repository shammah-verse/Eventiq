-- Eventiq Phase 2: vendor profiles, offerings, availability, event core, media.
-- No PostGIS/geo columns yet — location is stored as plain text (county) in
-- this phase. Phase 3 adds the geography column + GiST index when the
-- matching/ module needs real distance queries, per spec Section 10.

CREATE TABLE vendor_profiles (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id               UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    business_name         VARCHAR(255) NOT NULL,
    categories            TEXT[] NOT NULL DEFAULT '{}',
    bio                   TEXT,
    county                VARCHAR(128),
    service_area_radius_km INTEGER,
    verification_status   VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    response_time_avg_minutes INTEGER,
    rating_avg            NUMERIC(3, 2),
    rating_count          INTEGER NOT NULL DEFAULT 0,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    version                BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_vendor_profiles_user_id UNIQUE (user_id),
    CONSTRAINT ck_vendor_profiles_verification_status
        CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED', 'SUSPENDED'))
);

CREATE INDEX idx_vendor_profiles_county ON vendor_profiles (county);
CREATE INDEX idx_vendor_profiles_verification_status ON vendor_profiles (verification_status);
CREATE INDEX idx_vendor_profiles_categories ON vendor_profiles USING GIN (categories);

CREATE TABLE vendor_packages (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vendor_id   UUID NOT NULL REFERENCES vendor_profiles (id) ON DELETE CASCADE,
    name        VARCHAR(255) NOT NULL,
    description TEXT,
    price_min   NUMERIC(12, 2),
    price_max   NUMERIC(12, 2),
    active      BOOLEAN NOT NULL DEFAULT true,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    version     BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT ck_vendor_packages_price_range CHECK (price_max IS NULL OR price_min IS NULL OR price_max >= price_min)
);

CREATE INDEX idx_vendor_packages_vendor_id ON vendor_packages (vendor_id);

CREATE TABLE vendor_availability (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vendor_id            UUID NOT NULL REFERENCES vendor_profiles (id) ON DELETE CASCADE,
    working_hours        JSONB NOT NULL DEFAULT '{}',
    max_daily_bookings   INTEGER NOT NULL DEFAULT 1,
    auto_accept          BOOLEAN NOT NULL DEFAULT false,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    version              BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_vendor_availability_vendor_id UNIQUE (vendor_id),
    CONSTRAINT ck_vendor_availability_max_daily_bookings CHECK (max_daily_bookings >= 0)
);

CREATE TABLE vendor_blocked_dates (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vendor_id   UUID NOT NULL REFERENCES vendor_profiles (id) ON DELETE CASCADE,
    blocked_date DATE NOT NULL,
    reason      VARCHAR(255),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_vendor_blocked_dates UNIQUE (vendor_id, blocked_date)
);

CREATE INDEX idx_vendor_blocked_dates_vendor_id ON vendor_blocked_dates (vendor_id);

CREATE TABLE event_types (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name              VARCHAR(128) NOT NULL,
    base_unlock_price NUMERIC(12, 2) NOT NULL,
    active            BOOLEAN NOT NULL DEFAULT true,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    version           BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_event_types_name UNIQUE (name),
    CONSTRAINT ck_event_types_base_unlock_price CHECK (base_unlock_price >= 0)
);

CREATE TABLE events (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    referrer_id        UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    event_type_id      UUID NOT NULL REFERENCES event_types (id),
    host_name          VARCHAR(255) NOT NULL,
    host_phone         VARCHAR(32) NOT NULL,
    host_email         VARCHAR(255),
    county             VARCHAR(128) NOT NULL,
    budget_min         NUMERIC(12, 2),
    budget_max         NUMERIC(12, 2),
    event_date         DATE NOT NULL,
    services_needed    TEXT[] NOT NULL DEFAULT '{}',
    notes              TEXT,
    status             VARCHAR(32) NOT NULL DEFAULT 'OPEN',
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    version            BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT ck_events_budget_range CHECK (budget_max IS NULL OR budget_min IS NULL OR budget_max >= budget_min),
    CONSTRAINT ck_events_status CHECK (status IN ('OPEN', 'MATCHED', 'CLOSED', 'CANCELLED'))
);

CREATE INDEX idx_events_referrer_id ON events (referrer_id);
CREATE INDEX idx_events_event_type_id ON events (event_type_id);
CREATE INDEX idx_events_county ON events (county);
CREATE INDEX idx_events_status ON events (status);
CREATE INDEX idx_events_created_at ON events (created_at);

CREATE TABLE media_assets (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_type    VARCHAR(64) NOT NULL,
    owner_id      UUID NOT NULL,
    storage_key   VARCHAR(512) NOT NULL,
    content_type  VARCHAR(128) NOT NULL,
    status        VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    uploaded_by   UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    version       BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_media_assets_storage_key UNIQUE (storage_key),
    CONSTRAINT ck_media_assets_status CHECK (status IN ('PENDING', 'CONFIRMED', 'DELETED'))
);

CREATE INDEX idx_media_assets_owner ON media_assets (owner_type, owner_id);

-- Sample event types + a VENDOR_APPROVE-gated verification workflow need
-- *something* to point at, so seed a starter set now rather than leaving
-- vendor onboarding with no event types to reference (Section 9: "sample
-- event types"). Commission rules are seeded in Phase 3 once commission/
-- exists and can snapshot against these.
INSERT INTO event_types (name, base_unlock_price) VALUES
    ('Wedding', 1500.00),
    ('Corporate Event', 2000.00),
    ('Birthday Party', 800.00),
    ('Baby Shower', 600.00),
    ('Funeral / Memorial', 700.00);
