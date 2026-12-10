-- Reviews can be written for 14 days after this moment.
ALTER TABLE bookings ADD COLUMN completed_at TIMESTAMPTZ;
UPDATE bookings SET completed_at = updated_at WHERE status = 'COMPLETED';
ALTER TABLE bookings ADD CHECK (status <> 'COMPLETED' OR completed_at IS NOT NULL);

CREATE TABLE reviews (
    id         UUID PRIMARY KEY,
    booking_id UUID          NOT NULL REFERENCES bookings (id),
    -- The guest reviews the stay; the host reviews the guest.
    author     VARCHAR(10)   NOT NULL CHECK (author IN ('GUEST', 'HOST')),
    rating     INT           NOT NULL CHECK (rating BETWEEN 1 AND 5),
    body       VARCHAR(2000) NOT NULL CHECK (body <> ''),
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    -- The host's one public answer to a guest's review.
    reply      VARCHAR(2000) CHECK (reply IS NULL OR author = 'GUEST'),
    replied_at TIMESTAMPTZ,
    UNIQUE (booking_id, author)
);

-- The only place that decides what others may see: both sides have written, or
-- the 14 days are over. ReviewService.WINDOW must say the same number of days.
CREATE VIEW visible_reviews AS
SELECT r.*, b.property_id, b.guest_id
FROM reviews r JOIN bookings b ON b.id = r.booking_id
WHERE b.completed_at <= now() - INTERVAL '14 days'
   OR EXISTS (SELECT 1 FROM reviews other WHERE other.booking_id = r.booking_id AND other.author <> r.author);
