-- FTW-202: track the creator of a share link so driver/owner links can be revoked on reassignment.
BEGIN;

ALTER TABLE share_link
    ADD COLUMN IF NOT EXISTS created_by UUID REFERENCES user_profile (id) ON DELETE SET NULL;

COMMIT;
