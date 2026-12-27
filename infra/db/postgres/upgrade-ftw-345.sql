-- FTW-345: the link of a customer and the private link are two permissions, and an owner can also drive.
-- Users of today keep what they can do. Only the first run copies it: later the admin decides.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema()
                   AND table_name = 'user_profile' AND column_name = 'also_drives') THEN
        ALTER TABLE user_profile
            ADD COLUMN can_share_customer BOOLEAN NOT NULL DEFAULT FALSE,
            ADD COLUMN also_drives BOOLEAN NOT NULL DEFAULT FALSE;
        UPDATE user_profile SET can_share_customer = can_share_links, also_drives = (role = 'VEHICLE_OWNER');
    END IF;
END $$;
