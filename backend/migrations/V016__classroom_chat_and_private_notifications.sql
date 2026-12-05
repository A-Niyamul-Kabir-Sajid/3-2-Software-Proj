-- E4 multi-classroom migration: classroom-scoped chat messages, client deduplication, and private notification filtering.
\set ON_ERROR_STOP on
BEGIN;

CREATE TABLE IF NOT EXISTS chat_messages (
    id BIGSERIAL PRIMARY KEY,
    classroom_id BIGINT REFERENCES classroom(id) ON DELETE CASCADE,
    sender_id BIGINT NOT NULL REFERENCES users(id),
    content VARCHAR(2000) NOT NULL,
    sent_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    client_message_id VARCHAR(96)
);

ALTER TABLE chat_messages
    ADD COLUMN IF NOT EXISTS classroom_id BIGINT REFERENCES classroom(id) ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS client_message_id VARCHAR(96);

CREATE INDEX IF NOT EXISTS idx_chat_messages_sent_at
    ON chat_messages(sent_at);

CREATE INDEX IF NOT EXISTS idx_chat_messages_room_sent_at
    ON chat_messages(classroom_id, sent_at DESC, id DESC);

CREATE UNIQUE INDEX IF NOT EXISTS uk_chat_messages_room_client_msg
    ON chat_messages(classroom_id, sender_id, client_message_id)
    WHERE client_message_id IS NOT NULL;

ALTER TABLE classroom_notifications
    ADD COLUMN IF NOT EXISTS private_targeted BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE IF NOT EXISTS classroom_notification_recipients (
    notification_id BIGINT NOT NULL REFERENCES classroom_notifications(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id),
    PRIMARY KEY (notification_id, user_id)
);

COMMIT;
