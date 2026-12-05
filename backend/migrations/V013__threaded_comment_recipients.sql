-- E13 migration: add threading & explicit recipient membership to assignment comments,
-- and backfill legacy TEACHER_ONLY comments into comment_recipients explicitly.
\set ON_ERROR_STOP on
BEGIN;

ALTER TABLE comments
    ADD COLUMN IF NOT EXISTS classroom_id BIGINT REFERENCES classroom(id),
    ADD COLUMN IF NOT EXISTS parent_comment_id BIGINT REFERENCES comments(id);

CREATE INDEX IF NOT EXISTS idx_comments_classroom_assignment
    ON comments(classroom_id, assignment_id, created_at, id);

CREATE TABLE IF NOT EXISTS comment_recipients (
    comment_id BIGINT NOT NULL REFERENCES comments(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id),
    PRIMARY KEY (comment_id, user_id)
);

-- Backfill classroom_id from the parent assignment or designated legacy classroom when present.
UPDATE comments c
SET classroom_id = COALESCE(
        a.classroom_id,
        (SELECT id FROM classroom WHERE legacy_marker = 'original' LIMIT 1)
)
FROM assignments a
WHERE c.assignment_id = a.id
  AND c.classroom_id IS NULL;

-- Preserve old TEACHER_ONLY threads explicitly: comment author + assignment author + approved room teachers.
INSERT INTO comment_recipients(comment_id, user_id)
SELECT c.id, c.author_id
FROM comments c
WHERE c.visibility = 'TEACHER_ONLY'
ON CONFLICT DO NOTHING;

INSERT INTO comment_recipients(comment_id, user_id)
SELECT c.id, a.author_id
FROM comments c
JOIN assignments a ON a.id = c.assignment_id
WHERE c.visibility = 'TEACHER_ONLY'
ON CONFLICT DO NOTHING;

INSERT INTO comment_recipients(comment_id, user_id)
SELECT c.id, cm.user_id
FROM comments c
JOIN classroom_member cm ON cm.room_id = c.classroom_id
WHERE c.visibility = 'TEACHER_ONLY'
  AND cm.approved = true
  AND cm.role = 'TEACHER'
ON CONFLICT DO NOTHING;

DO $$
DECLARE
    missing_authors BIGINT;
BEGIN
    SELECT COUNT(*) INTO missing_authors
    FROM comments c
    WHERE c.visibility = 'TEACHER_ONLY'
      AND NOT EXISTS (
          SELECT 1
          FROM comment_recipients cr
          WHERE cr.comment_id = c.id
            AND cr.user_id = c.author_id
      );

    IF missing_authors > 0 THEN
        RAISE EXCEPTION 'E13 verification failed: % TEACHER_ONLY comment(s) missing author recipient row', missing_authors;
    END IF;
END $$;

COMMIT;
