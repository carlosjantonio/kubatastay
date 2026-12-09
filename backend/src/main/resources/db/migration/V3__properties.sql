CREATE TABLE properties (
    id                  UUID PRIMARY KEY,
    owner_id            UUID          NOT NULL REFERENCES users (id),
    type                VARCHAR(20)   NOT NULL CHECK (type IN ('HOTEL', 'GUESTHOUSE', 'HOME')),
    status              VARCHAR(20)   NOT NULL CHECK (status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED')),
    title               VARCHAR(120)  NOT NULL,
    description         TEXT          NOT NULL DEFAULT '',
    house_rules         TEXT          NOT NULL DEFAULT '',
    province            VARCHAR(60)   NOT NULL,
    city                VARCHAR(80)   NOT NULL,
    neighbourhood       VARCHAR(80),
    address             VARCHAR(200)  NOT NULL DEFAULT '',
    latitude            NUMERIC(9, 6) CHECK (latitude BETWEEN -90 AND 90),
    longitude           NUMERIC(9, 6) CHECK (longitude BETWEEN -180 AND 180),
    check_in_from       TIME,
    check_out_until     TIME,
    cancellation_policy VARCHAR(20)   NOT NULL CHECK (cancellation_policy IN ('FLEXIBLE', 'MODERATE', 'STRICT')),
    -- Whole homes only; hotels and guesthouses describe capacity per room type.
    max_guests          INT CHECK (max_guests > 0),
    bedrooms            INT CHECK (bedrooms >= 0),
    bathrooms           INT CHECK (bathrooms >= 0),
    rejection_reason    VARCHAR(500),
    submitted_at        TIMESTAMPTZ,
    reviewed_at         TIMESTAMPTZ,
    reviewed_by         UUID REFERENCES users (id),
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX properties_owner_idx ON properties (owner_id);
CREATE INDEX properties_status_idx ON properties (status, submitted_at);
CREATE INDEX properties_city_idx ON properties (lower(city)) WHERE status = 'APPROVED';

CREATE TABLE property_amenities (
    property_id UUID        NOT NULL REFERENCES properties (id) ON DELETE CASCADE,
    amenity     VARCHAR(40) NOT NULL,
    PRIMARY KEY (property_id, amenity)
);

CREATE TABLE room_types (
    id          UUID PRIMARY KEY,
    property_id UUID         NOT NULL REFERENCES properties (id) ON DELETE CASCADE,
    name        VARCHAR(80)  NOT NULL,
    description TEXT         NOT NULL DEFAULT '',
    capacity    INT          NOT NULL CHECK (capacity > 0),
    beds        VARCHAR(120) NOT NULL DEFAULT '',
    unit_count  INT          NOT NULL CHECK (unit_count > 0),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX room_types_property_idx ON room_types (property_id);

CREATE TABLE property_photos (
    id           UUID PRIMARY KEY,
    property_id  UUID         NOT NULL REFERENCES properties (id) ON DELETE CASCADE,
    storage_key  VARCHAR(200) NOT NULL,
    content_type VARCHAR(40)  NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    position     INT          NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX property_photos_property_idx ON property_photos (property_id, position);
