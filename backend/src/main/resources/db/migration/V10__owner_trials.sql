-- Every owner's free trial starts when their first listing goes live.
CREATE TABLE owner_trials (
    owner_id   UUID PRIMARY KEY REFERENCES users (id),
    started_on DATE NOT NULL,
    -- The last free day.
    ends_on    DATE NOT NULL,
    CHECK (ends_on >= started_on)
);

INSERT INTO owner_trials (owner_id, started_on, ends_on)
SELECT owner_id, first_live, first_live + INTERVAL '3 months'
FROM (SELECT owner_id, (min(coalesce(reviewed_at, created_at)) AT TIME ZONE 'Africa/Luanda')::date AS first_live
      FROM properties WHERE status = 'APPROVED' GROUP BY owner_id) live;

-- Plans are limited by bookings confirmed per month. Earlier bookings were
-- confirmed at most a day after they were made, so that is close enough.
ALTER TABLE bookings ADD COLUMN confirmed_at TIMESTAMPTZ;
UPDATE bookings SET confirmed_at = created_at WHERE status IN ('CONFIRMED', 'CHECKED_IN', 'COMPLETED', 'NO_SHOW');
