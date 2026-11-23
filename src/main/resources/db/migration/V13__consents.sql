CREATE TABLE consents (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type        VARCHAR(30)  NOT NULL,
    version     VARCHAR(20)  NOT NULL,
    accepted_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_consents_user_type_version UNIQUE (user_id, type, version)
);
