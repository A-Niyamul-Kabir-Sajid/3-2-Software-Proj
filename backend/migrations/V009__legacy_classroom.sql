-- Execute with psql in a maintenance window after E9 creates its additive tables.
-- Supply a session-local e9_roster(email text PRIMARY KEY, role text NOT NULL)
-- and a psql variable creator_email. No existing account is enrolled implicitly.
\set ON_ERROR_STOP on
BEGIN;
LOCK TABLE classroom IN SHARE ROW EXCLUSIVE MODE;
CREATE TEMP TABLE e9_creator ON COMMIT DROP AS
SELECT id, email FROM users WHERE email = :'creator_email' AND enabled;
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM classroom WHERE legacy_marker = 'original') THEN
        RAISE EXCEPTION 'Legacy classroom already migrated';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM e9_creator c JOIN pg_temp.e9_roster r USING (email)
                   WHERE r.role IN ('TEACHER', 'CR')) THEN
        RAISE EXCEPTION 'Choose an enabled teacher or CR from the roster as creator';
    END IF;
    IF EXISTS (SELECT 1 FROM pg_temp.e9_roster r LEFT JOIN users u USING (email)
               WHERE u.id IS NULL OR NOT u.enabled OR NOT EXISTS (
                 SELECT 1 FROM user_roles ur JOIN roles p ON p.id = ur.role_id
                 WHERE ur.user_id = u.id AND p.name = r.role)
               OR EXISTS (SELECT 1 FROM user_roles ur JOIN roles p ON p.id = ur.role_id
                 WHERE ur.user_id = u.id AND p.name NOT IN ('STUDENT', r.role))) THEN
        RAISE EXCEPTION 'Roster contains an unknown, disabled or role-incompatible user';
    END IF;
END $$;
INSERT INTO classroom(name, creator_id, legacy_marker, student_key, created_at, updated_at)
SELECT 'Legacy classroom', id, 'original', gen_random_uuid()::text, now(), now() FROM e9_creator;
INSERT INTO class_section(room_id, name, created_at, updated_at)
SELECT id, 'General', now(), now() FROM classroom WHERE legacy_marker = 'original';
INSERT INTO classroom_member(room_id, section_id, user_id, role, approved, created_at, updated_at)
SELECT s.room_id, s.id, u.id, r.role, true, now(), now()
FROM pg_temp.e9_roster r JOIN users u USING (email)
CROSS JOIN classroom c JOIN class_section s ON s.room_id = c.id
WHERE c.legacy_marker = 'original' AND s.name = 'General';
COMMIT;
