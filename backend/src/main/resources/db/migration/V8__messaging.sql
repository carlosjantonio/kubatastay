-- One conversation for each guest and listing. The host is the listing's owner.
CREATE TABLE conversations (
    id                UUID PRIMARY KEY,
    property_id       UUID        NOT NULL REFERENCES properties (id),
    guest_id          UUID        NOT NULL REFERENCES users (id),
    -- Null until someone writes; empty conversations are not listed.
    last_message_id   BIGINT,
    -- The newest message each side has seen, and the newest one an email went out for.
    guest_read_id     BIGINT      NOT NULL DEFAULT 0,
    host_read_id      BIGINT      NOT NULL DEFAULT 0,
    guest_notified_id BIGINT      NOT NULL DEFAULT 0,
    host_notified_id  BIGINT      NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (property_id, guest_id)
);

CREATE INDEX conversations_guest_idx ON conversations (guest_id);

CREATE TABLE messages (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    conversation_id UUID          NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    sender_id       UUID          NOT NULL REFERENCES users (id),
    body            VARCHAR(2000) NOT NULL CHECK (body <> ''),
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX messages_conversation_idx ON messages (conversation_id, id);
