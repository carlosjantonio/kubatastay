-- A "unit" is what gets booked: a room type, or the whole property when
-- room_type_id is null (homes). Prices are whole kwanza.
CREATE TABLE unit_pricing (
    id            UUID PRIMARY KEY,
    property_id   UUID        NOT NULL REFERENCES properties (id) ON DELETE CASCADE,
    room_type_id  UUID REFERENCES room_types (id) ON DELETE CASCADE,
    base_price    BIGINT      NOT NULL CHECK (base_price > 0),
    weekend_price BIGINT CHECK (weekend_price > 0),
    min_stay      INT         NOT NULL DEFAULT 1 CHECK (min_stay BETWEEN 1 AND 30),
    cleaning_fee  BIGINT      NOT NULL DEFAULT 0 CHECK (cleaning_fee >= 0),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT unit_pricing_unit_key UNIQUE NULLS NOT DISTINCT (property_id, room_type_id)
);

-- Nights that differ from the defaults. No row: normal price, every unit for sale.
CREATE TABLE calendar_days (
    id              UUID PRIMARY KEY,
    property_id     UUID NOT NULL REFERENCES properties (id) ON DELETE CASCADE,
    room_type_id    UUID REFERENCES room_types (id) ON DELETE CASCADE,
    day             DATE NOT NULL,
    price           BIGINT CHECK (price > 0),
    -- How many units are for sale that night; 0 closes it.
    available_units INT CHECK (available_units >= 0),
    CONSTRAINT calendar_days_unit_day_key UNIQUE NULLS NOT DISTINCT (property_id, room_type_id, day)
);
