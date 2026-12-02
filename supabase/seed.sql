-- ============================================================================
-- RetroOpt Seed Data
-- Populates realistic venues, events, shows, and a 50-seat Flash-Sale show
-- (show_id = 33333333-3333-3333-3333-333333333301) for load & concurrency tests.
-- ============================================================================

INSERT INTO public.venues (id, name, city, address, total_capacity)
VALUES
    ('11111111-1111-1111-1111-111111111101', 'DY Patil Stadium Arena', 'Mumbai', 'Sector 7, Nerul, Navi Mumbai 400706', 45000),
    ('11111111-1111-1111-1111-111111111102', 'Indira Gandhi Indoor Dome', 'New Delhi', 'IP Estate, New Delhi 110002', 15000)
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.events (id, title, category, description, duration_minutes, status)
VALUES
    ('22222222-2222-2222-2222-222222222201', 'Coldplay: Music of the Spheres (Flash Sale)', 'CONCERT', 'High-demand stadium concert with 50 flash-sale release seats.', 180, 'ACTIVE'),
    ('22222222-2222-2222-2222-222222222202', 'Rajdhani Express 12951 Special Coach Release', 'TRANSIT', 'Tatkal-style high-concurrency rail seat allocation demo.', 960, 'ACTIVE')
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.shows (id, event_id, venue_id, starts_at, ends_at, base_price, currency, status)
VALUES
    (
        '33333333-3333-3333-3333-333333333301',
        '22222222-2222-2222-2222-222222222201',
        '11111111-1111-1111-1111-111111111101',
        now() + INTERVAL '30 days',
        now() + INTERVAL '30 days' + INTERVAL '3 hours',
        2500.00,
        'INR',
        'ON_SALE'
    ),
    (
        '33333333-3333-3333-3333-333333333302',
        '22222222-2222-2222-2222-222222222202',
        '11111111-1111-1111-1111-111111111102',
        now() + INTERVAL '7 days',
        now() + INTERVAL '7 days' + INTERVAL '16 hours',
        1850.00,
        'INR',
        'ON_SALE'
    )
ON CONFLICT (id) DO NOTHING;

-- Generate 50 seats for Flash-Sale Show 33333333-3333-3333-3333-333333333301:
-- 5 rows (A-E) x 10 seats (1-10) = 50 seats
INSERT INTO public.seats (show_id, section, row_label, seat_number, price, status)
SELECT
    '33333333-3333-3333-3333-333333333301'::UUID,
    CASE WHEN r IN ('A', 'B') THEN 'VIP' ELSE 'GOLD' END,
    r,
    n::TEXT,
    CASE WHEN r IN ('A', 'B') THEN 4500.00 ELSE 2500.00 END,
    'AVAILABLE'
FROM unnest(ARRAY['A', 'B', 'C', 'D', 'E']) AS r
CROSS JOIN generate_series(1, 10) AS n
ON CONFLICT (show_id, section, row_label, seat_number) DO NOTHING;

-- Generate 20 seats for Transit Show 33333333-3333-3333-3333-333333333302:
INSERT INTO public.seats (show_id, section, row_label, seat_number, price, status)
SELECT
    '33333333-3333-3333-3333-333333333302'::UUID,
    'B1',
    r,
    n::TEXT,
    1850.00,
    'AVAILABLE'
FROM unnest(ARRAY['L', 'U']) AS r
CROSS JOIN generate_series(1, 10) AS n
ON CONFLICT (show_id, section, row_label, seat_number) DO NOTHING;
