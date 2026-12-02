-- ============================================================================
-- RetroOpt Distributed Ticket Booking & Flash-Sale Engine
-- Phase 1 Initial Schema (Owned exclusively by Supabase Migrations)
-- Hibernate runs with spring.jpa.hibernate.ddl-auto=validate against this schema.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ----------------------------------------------------------------------------
-- 1. VENUES
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.venues (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name            VARCHAR(200) NOT NULL,
    city            VARCHAR(120) NOT NULL,
    address         VARCHAR(500) NOT NULL,
    total_capacity  INTEGER NOT NULL CHECK (total_capacity > 0),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_venues_city ON public.venues (city);

-- ----------------------------------------------------------------------------
-- 2. EVENTS
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.events (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title             VARCHAR(255) NOT NULL,
    category          VARCHAR(80) NOT NULL,
    description       TEXT,
    duration_minutes  INTEGER NOT NULL CHECK (duration_minutes > 0),
    status            VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_events_status_category ON public.events (status, category);

-- ----------------------------------------------------------------------------
-- 3. SHOWS
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.shows (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id    UUID NOT NULL REFERENCES public.events (id) ON DELETE CASCADE,
    venue_id    UUID NOT NULL REFERENCES public.venues (id) ON DELETE CASCADE,
    starts_at   TIMESTAMPTZ NOT NULL,
    ends_at     TIMESTAMPTZ NOT NULL,
    base_price  NUMERIC(10, 2) NOT NULL CHECK (base_price >= 0),
    currency    VARCHAR(3) NOT NULL DEFAULT 'INR',
    status      VARCHAR(32) NOT NULL DEFAULT 'SCHEDULED',
    version     BIGINT NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_shows_time_window CHECK (ends_at > starts_at)
);

CREATE INDEX IF NOT EXISTS idx_shows_event_starts ON public.shows (event_id, starts_at);
CREATE INDEX IF NOT EXISTS idx_shows_venue_starts ON public.shows (venue_id, starts_at);

-- ----------------------------------------------------------------------------
-- 4. SEATS (Optimistic Locking via `version`)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.seats (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    show_id              UUID NOT NULL REFERENCES public.shows (id) ON DELETE CASCADE,
    section              VARCHAR(64) NOT NULL,
    row_label            VARCHAR(16) NOT NULL,
    seat_number          VARCHAR(16) NOT NULL,
    price                NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    status               VARCHAR(32) NOT NULL DEFAULT 'AVAILABLE',
    locked_until         TIMESTAMPTZ,
    locked_by_booking_id UUID,
    version              BIGINT NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_seats_show_position UNIQUE (show_id, section, row_label, seat_number),
    CONSTRAINT chk_seats_status CHECK (status IN ('AVAILABLE', 'LOCKED', 'BOOKED'))
);

CREATE INDEX IF NOT EXISTS idx_seats_show_status ON public.seats (show_id, status);
CREATE INDEX IF NOT EXISTS idx_seats_locked_until ON public.seats (status, locked_until)
    WHERE status = 'LOCKED';

-- ----------------------------------------------------------------------------
-- 5. BOOKINGS
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.bookings (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID NOT NULL,
    show_id          UUID NOT NULL REFERENCES public.shows (id) ON DELETE RESTRICT,
    status           VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    total_amount     NUMERIC(10, 2) NOT NULL CHECK (total_amount >= 0),
    currency         VARCHAR(3) NOT NULL DEFAULT 'INR',
    idempotency_key  VARCHAR(128),
    qr_ticket_path   VARCHAR(512),
    failure_reason   VARCHAR(500),
    expires_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_bookings_status CHECK (status IN ('PENDING', 'CONFIRMED', 'FAILED', 'EXPIRED', 'CANCELLED'))
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_bookings_user_idempotency
    ON public.bookings (user_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_bookings_user_created ON public.bookings (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_bookings_pending_expires ON public.bookings (status, expires_at)
    WHERE status = 'PENDING';

-- ----------------------------------------------------------------------------
-- 6. BOOKING_SEATS (Database-level final safety net against double-booking)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.booking_seats (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id  UUID NOT NULL REFERENCES public.bookings (id) ON DELETE CASCADE,
    seat_id     UUID NOT NULL REFERENCES public.seats (id) ON DELETE RESTRICT,
    show_id     UUID NOT NULL REFERENCES public.shows (id) ON DELETE RESTRICT,
    price_paid  NUMERIC(10, 2) NOT NULL CHECK (price_paid >= 0),
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_booking_seats_booking_seat UNIQUE (booking_id, seat_id)
);

-- Critical safety net: PostgreSQL guarantees at most ONE active reservation per seat.
-- Compensating transactions mark is_active = FALSE before reverting seat status to AVAILABLE.
CREATE UNIQUE INDEX IF NOT EXISTS uq_booking_seats_active_seat
    ON public.booking_seats (seat_id)
    WHERE is_active = TRUE;

CREATE INDEX IF NOT EXISTS idx_booking_seats_booking_id ON public.booking_seats (booking_id);

-- ----------------------------------------------------------------------------
-- 7. SUPABASE STORAGE BUCKET (QR Ticket Artifacts)
-- Guarded so plain PostgreSQL Testcontainers execute cleanly without storage schema.
-- ----------------------------------------------------------------------------
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'storage' AND table_name = 'buckets'
    ) THEN
        INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
        VALUES ('tickets', 'tickets', FALSE, 2097152, ARRAY['image/png'])
        ON CONFLICT (id) DO NOTHING;
    END IF;
END $$;
