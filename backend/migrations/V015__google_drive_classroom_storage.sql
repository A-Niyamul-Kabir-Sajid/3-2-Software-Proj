-- E15 migration: per-classroom Google Drive OAuth connections, states, and Drive attachment metadata.
\set ON_ERROR_STOP on
BEGIN;

CREATE TABLE IF NOT EXISTS classroom_drive_connections (
    id BIGSERIAL PRIMARY KEY,
    classroom_id BIGINT NOT NULL UNIQUE REFERENCES classroom(id) ON DELETE CASCADE,
    owner_user_id BIGINT NOT NULL REFERENCES users(id),
    connected_account_email VARCHAR(255),
    folder_id VARCHAR(255),
    folder_name VARCHAR(255),
    encrypted_refresh_token TEXT,
    granted_scope VARCHAR(255) NOT NULL,
    status VARCHAR(30) NOT NULL,
    last_error VARCHAR(500),
    connected_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS drive_oauth_states (
    id BIGSERIAL PRIMARY KEY,
    state_token VARCHAR(96) NOT NULL UNIQUE,
    classroom_id BIGINT NOT NULL REFERENCES classroom(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id),
    mode VARCHAR(20) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE attachments
    ADD COLUMN IF NOT EXISTS provider_file_id VARCHAR(255),
    ADD COLUMN IF NOT EXISTS provider_folder_id VARCHAR(255),
    ADD COLUMN IF NOT EXISTS parent_item_type VARCHAR(30),
    ADD COLUMN IF NOT EXISTS parent_item_id BIGINT,
    ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(120),
    ADD COLUMN IF NOT EXISTS external_sharing_note VARCHAR(300);

CREATE UNIQUE INDEX IF NOT EXISTS uk_attachments_room_idempotency
    ON attachments(classroom_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

COMMIT;
