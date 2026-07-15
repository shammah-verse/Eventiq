-- Eventiq Phase 4: trust & engagement — reviews, messaging, notifications,
-- post-unlock booking confirmation, and transport-specific listings.

-- ---------------------------------------------------------------------------
-- reviews
-- ---------------------------------------------------------------------------
CREATE TABLE reviews (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reviewer_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    reviewee_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    context         VARCHAR(32) NOT NULL,
    lead_unlock_id  UUID REFERENCES lead_unlocks (id),
    rating          SMALLINT NOT NULL,
    comment         VARCHAR(2000),
    moderation_status VARCHAR(24) NOT NULL DEFAULT 'PUBLISHED',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT ck_reviews_context CHECK (context IN ('HOST_TO_VENDOR', 'VENDOR_TO_HOST', 'REFERRER_RATING')),
    CONSTRAINT ck_reviews_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT ck_reviews_moderation_status CHECK (moderation_status IN ('PUBLISHED', 'REMOVED')),
    CONSTRAINT ck_reviews_not_self CHECK (reviewer_id != reviewee_id)
);

CREATE INDEX idx_reviews_reviewee_id ON reviews (reviewee_id);
CREATE INDEX idx_reviews_lead_unlock_id ON reviews (lead_unlock_id);

-- One review per (reviewer, lead unlock) — prevents a vendor or referrer
-- from posting duplicate reviews for the same transaction. Partial (only
-- when lead_unlock_id IS NOT NULL) rather than a plain UNIQUE column pair:
-- a reviewer may still leave multiple unverified (lead_unlock_id NULL)
-- reviews for different people — see Review entity Javadoc for what
-- "verified" means. A plain UNIQUE(reviewer_id, lead_unlock_id) would
-- incorrectly treat every NULL as colliding with every other NULL for
-- that reviewer, blocking that entirely.
CREATE UNIQUE INDEX uq_reviews_reviewer_lead_unlock
    ON reviews (reviewer_id, lead_unlock_id) WHERE lead_unlock_id IS NOT NULL;

-- ---------------------------------------------------------------------------
-- messaging (Lead-scoped conversations between referrer and vendor)
-- ---------------------------------------------------------------------------
CREATE TABLE conversations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lead_id         UUID NOT NULL REFERENCES leads (id) ON DELETE CASCADE,
    referrer_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    vendor_user_id  UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_conversations_lead_vendor UNIQUE (lead_id, vendor_user_id)
);

CREATE INDEX idx_conversations_referrer_id ON conversations (referrer_id);
CREATE INDEX idx_conversations_vendor_user_id ON conversations (vendor_user_id);

CREATE TABLE messages (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id   UUID NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    sender_id         UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    content           VARCHAR(4000) NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_messages_conversation_id_created_at ON messages (conversation_id, created_at);

-- ---------------------------------------------------------------------------
-- notifications
-- ---------------------------------------------------------------------------
CREATE TABLE notifications (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type        VARCHAR(64) NOT NULL,
    title       VARCHAR(255) NOT NULL,
    body        VARCHAR(2000),
    read        BOOLEAN NOT NULL DEFAULT false,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_notifications_user_id_created_at ON notifications (user_id, created_at);
CREATE INDEX idx_notifications_user_id_unread ON notifications (user_id) WHERE read = false;

-- ---------------------------------------------------------------------------
-- booking (post-unlock confirmation)
-- ---------------------------------------------------------------------------
CREATE TABLE bookings (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lead_unlock_id      UUID NOT NULL REFERENCES lead_unlocks (id) ON DELETE CASCADE,
    status              VARCHAR(24) NOT NULL DEFAULT 'PENDING_CONFIRMATION',
    booking_fee_amount  NUMERIC(12, 2),
    confirmed_at        TIMESTAMPTZ,
    cancelled_at        TIMESTAMPTZ,
    cancellation_reason VARCHAR(1000),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_bookings_lead_unlock_id UNIQUE (lead_unlock_id),
    CONSTRAINT ck_bookings_status CHECK (status IN ('PENDING_CONFIRMATION', 'CONFIRMED', 'CANCELLED')),
    CONSTRAINT ck_bookings_fee_nonnegative CHECK (booking_fee_amount IS NULL OR booking_fee_amount >= 0)
);

CREATE INDEX idx_bookings_status ON bookings (status);

-- ---------------------------------------------------------------------------
-- transport (specialization for TRANSPORT-category vendors)
-- ---------------------------------------------------------------------------
CREATE TABLE transport_listings (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vendor_id         UUID NOT NULL REFERENCES vendor_profiles (id) ON DELETE CASCADE,
    vehicle_type      VARCHAR(64) NOT NULL,
    capacity          INTEGER NOT NULL,
    flat_rate         NUMERIC(12, 2),
    rate_per_km       NUMERIC(12, 2),
    active            BOOLEAN NOT NULL DEFAULT true,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    version           BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT ck_transport_listings_capacity_positive CHECK (capacity > 0),
    CONSTRAINT ck_transport_listings_has_a_rate CHECK (flat_rate IS NOT NULL OR rate_per_km IS NOT NULL)
);

CREATE INDEX idx_transport_listings_vendor_id ON transport_listings (vendor_id);

CREATE TABLE transport_bookings (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id          UUID NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    transport_listing_id UUID NOT NULL REFERENCES transport_listings (id),
    pickup_location     VARCHAR(255) NOT NULL,
    dropoff_location    VARCHAR(255) NOT NULL,
    trip_date           DATE NOT NULL,
    notes               VARCHAR(1000),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_transport_bookings_booking_id UNIQUE (booking_id)
);

CREATE INDEX idx_transport_bookings_listing_id ON transport_bookings (transport_listing_id);

-- ---------------------------------------------------------------------------
-- new permission this phase introduces
-- ---------------------------------------------------------------------------
INSERT INTO permissions (name, description) VALUES
    ('REVIEW_MODERATE', 'Remove or restore reviews');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.name = 'SUPER_ADMIN' AND p.name = 'REVIEW_MODERATE';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.name = 'REVIEW_MODERATE'
WHERE r.name = 'ADMIN';
