CREATE TABLE users (
    id             UUID PRIMARY KEY,
    full_name      VARCHAR(120) NOT NULL,
    email          VARCHAR(254) NOT NULL,
    phone          VARCHAR(20)  NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    phone_verified BOOLEAN      NOT NULL DEFAULT FALSE,
    locale         VARCHAR(10)  NOT NULL DEFAULT 'pt-AO',
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Emails are compared case-insensitively.
CREATE UNIQUE INDEX users_email_key ON users (lower(email));
CREATE UNIQUE INDEX users_phone_key ON users (phone);

CREATE TABLE user_roles (
    user_id UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role    VARCHAR(30) NOT NULL,
    PRIMARY KEY (user_id, role),
    CONSTRAINT user_roles_role_check CHECK (role IN ('GUEST', 'HOST', 'PROPERTY_MANAGER', 'ADMIN'))
);

CREATE TABLE phone_verification_codes (
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    phone      VARCHAR(20) NOT NULL,
    code_hash  VARCHAR(64) NOT NULL,
    attempts   INT         NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX phone_verification_codes_user_idx ON phone_verification_codes (user_id, created_at DESC);
