-- E14 migration: classroom-scoped assistant actions with preview binding/snapshots and durable classroom notifications.
\set ON_ERROR_STOP on
BEGIN;

ALTER TABLE assistant_actions
    ADD COLUMN IF NOT EXISTS classroom_id BIGINT REFERENCES classroom(id),
    ADD COLUMN IF NOT EXISTS preview_hash VARCHAR(64),
    ADD COLUMN IF NOT EXISTS version_snapshot_json TEXT,
    ADD COLUMN IF NOT EXISTS operation_id UUID,
    ADD COLUMN IF NOT EXISTS revision BIGINT NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_assistant_actions_room_creator
    ON assistant_actions(classroom_id, created_by_id, status, created_at DESC);

CREATE TABLE IF NOT EXISTS classroom_notifications (
    id BIGSERIAL PRIMARY KEY,
    classroom_id BIGINT NOT NULL REFERENCES classroom(id) ON DELETE CASCADE,
    section_id BIGINT REFERENCES class_section(id) ON DELETE SET NULL,
    actor_id BIGINT NOT NULL REFERENCES users(id),
    event_type VARCHAR(50) NOT NULL,
    title VARCHAR(180) NOT NULL,
    message TEXT NOT NULL,
    dedupe_key VARCHAR(120) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_classroom_notifications_room
    ON classroom_notifications(classroom_id, created_at DESC, id DESC);

COMMIT;
