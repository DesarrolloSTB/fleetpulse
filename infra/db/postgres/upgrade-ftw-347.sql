-- FTW-347: when the link of a trip was sent by email, so that nobody sends it twice in five minutes.
ALTER TABLE share_link ADD COLUMN IF NOT EXISTS emailed_at TIMESTAMPTZ;
