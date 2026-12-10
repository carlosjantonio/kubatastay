-- A paused listing is hidden and takes no bookings until an admin resumes it.
ALTER TABLE properties DROP CONSTRAINT properties_status_check;
ALTER TABLE properties ADD CONSTRAINT properties_status_check
    CHECK (status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED', 'PAUSED'));
ALTER TABLE properties ADD COLUMN pause_reason VARCHAR(500);
ALTER TABLE properties ADD COLUMN paused_by UUID REFERENCES users (id);

-- Who an owner is and that they may rent the place out. The files are private
-- and deleted when a request is rejected, hence the nullable keys.
CREATE TABLE host_verifications (
    owner_id         UUID PRIMARY KEY REFERENCES users (id),
    status           VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    id_type          VARCHAR(20) NOT NULL CHECK (id_type IN ('BI', 'PASSPORT')),
    id_key           VARCHAR(200),
    id_content_type  VARCHAR(50) NOT NULL,
    proof_key          VARCHAR(200),
    proof_content_type VARCHAR(50) NOT NULL,
    rejection_reason VARCHAR(500),
    submitted_at     TIMESTAMPTZ NOT NULL,
    decided_at       TIMESTAMPTZ,
    decided_by       UUID REFERENCES users (id)
);

CREATE INDEX host_verifications_status_idx ON host_verifications (status, submitted_at);

-- A guest's problem with a stay, settled by an admin. One per booking.
CREATE TABLE disputes (
    id          UUID PRIMARY KEY,
    booking_id  UUID          NOT NULL UNIQUE REFERENCES bookings (id),
    category    VARCHAR(20)   NOT NULL CHECK (category IN ('NO_ACCESS', 'NOT_AS_DESCRIBED', 'NOT_CLEAN', 'UNSAFE', 'OTHER')),
    description VARCHAR(2000) NOT NULL CHECK (description <> ''),
    opened_at   TIMESTAMPTZ   NOT NULL,
    resolution  VARCHAR(2000),
    resolved_at TIMESTAMPTZ,
    resolved_by UUID REFERENCES users (id),
    CHECK ((resolved_at IS NULL) = (resolution IS NULL))
);

CREATE INDEX disputes_open_idx ON disputes (opened_at) WHERE resolved_at IS NULL;

-- Reviews that break the rules: gone from lists and averages, but counted as removed.
ALTER TABLE reviews ADD COLUMN hidden_at TIMESTAMPTZ;
ALTER TABLE reviews ADD COLUMN hidden_by UUID REFERENCES users (id);

DROP VIEW visible_reviews;
CREATE VIEW published_reviews AS
SELECT r.*, b.property_id, b.guest_id
FROM reviews r JOIN bookings b ON b.id = r.booking_id
WHERE b.completed_at <= now() - INTERVAL '14 days'
   OR EXISTS (SELECT 1 FROM reviews other WHERE other.booking_id = r.booking_id AND other.author <> r.author);
CREATE VIEW visible_reviews AS SELECT * FROM published_reviews WHERE hidden_at IS NULL;

ALTER TABLE owner_trials ADD COLUMN changed_by UUID REFERENCES users (id);
