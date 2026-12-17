-- How the app sends email, set by an admin. One row at most; without it the
-- MAIL_* environment variables apply. The password is encrypted with SETTINGS_SECRET.
CREATE TABLE mail_settings (
    id           SMALLINT     PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    host         VARCHAR(255) NOT NULL CHECK (host <> ''),
    port         INTEGER      NOT NULL CHECK (port BETWEEN 1 AND 65535),
    security     VARCHAR(10)  NOT NULL CHECK (security IN ('NONE', 'STARTTLS', 'SSL')),
    username     VARCHAR(255),
    password     TEXT,
    from_name    VARCHAR(100) NOT NULL,
    from_address VARCHAR(255) NOT NULL CHECK (from_address <> ''),
    updated_at   TIMESTAMPTZ  NOT NULL,
    updated_by   UUID         NOT NULL REFERENCES users (id)
);
