-- Lets the exclusion constraint below compare ids and numbers as well as date ranges.
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE bookings (
    id                  UUID PRIMARY KEY,
    property_id         UUID         NOT NULL REFERENCES properties (id),
    -- Null for a whole home. A booked room type cannot be deleted.
    room_type_id        UUID REFERENCES room_types (id),
    -- Null when the owner wrote down a WhatsApp or phone booking.
    guest_id            UUID REFERENCES users (id),
    source              VARCHAR(20)  NOT NULL CHECK (source IN ('APP', 'WHATSAPP', 'PHONE', 'OTHER')),
    status              VARCHAR(20)  NOT NULL CHECK (status IN ('REQUESTED', 'CONFIRMED', 'CHECKED_IN', 'COMPLETED',
                                                                'DECLINED', 'EXPIRED', 'NO_SHOW', 'CANCELLED')),
    guest_name          VARCHAR(120) NOT NULL,
    guest_phone         VARCHAR(20),
    guest_email         VARCHAR(254),
    check_in            DATE         NOT NULL,
    check_out           DATE         NOT NULL,
    rooms               INT          NOT NULL CHECK (rooms > 0),
    guests              INT          NOT NULL CHECK (guests > 0),
    -- Agreed when the booking was made; later price changes do not touch it. Whole kwanza.
    total               BIGINT       NOT NULL CHECK (total >= 0),
    cancellation_policy VARCHAR(20)  NOT NULL CHECK (cancellation_policy IN ('FLEXIBLE', 'MODERATE', 'STRICT')),
    message             VARCHAR(1000) NOT NULL DEFAULT '',
    -- Why the owner declined, or why either side cancelled.
    reason              VARCHAR(500),
    cancelled_by        VARCHAR(10) CHECK (cancelled_by IN ('GUEST', 'HOST')),
    -- When an unanswered request lapses. Null for bookings the owner wrote down.
    expires_at          TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK (check_out > check_in),
    CHECK (guest_id IS NOT NULL OR source <> 'APP')
);

CREATE INDEX bookings_property_idx ON bookings (property_id, check_in);
CREATE INDEX bookings_guest_idx ON bookings (guest_id, created_at DESC);
CREATE INDEX bookings_room_type_idx ON bookings (room_type_id);
CREATE INDEX bookings_expiry_idx ON bookings (expires_at) WHERE status = 'REQUESTED';

-- One row for each room a confirmed booking holds. unit_id is the room type, or
-- the property for a home; unit_no runs from 1 to the number of identical rooms.
-- The constraint makes double booking impossible, whatever the application does.
CREATE TABLE booked_rooms (
    booking_id UUID      NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    unit_id    UUID      NOT NULL,
    unit_no    INT       NOT NULL CHECK (unit_no > 0),
    stay       DATERANGE NOT NULL CHECK (NOT isempty(stay)),
    PRIMARY KEY (booking_id, unit_no),
    CONSTRAINT booked_rooms_no_double_booking
        EXCLUDE USING gist (unit_id WITH =, unit_no WITH =, stay WITH &&)
);
