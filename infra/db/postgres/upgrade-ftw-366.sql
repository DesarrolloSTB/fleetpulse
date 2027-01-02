-- FTW-366: an address also has its area and its province.
-- The table is only a copy of the answers of Photon: it starts empty once, so each place is asked again with them.
DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM information_schema.columns
                   WHERE table_schema = current_schema() AND table_name = 'address' AND column_name = 'province') THEN
        ALTER TABLE address ADD COLUMN area TEXT, ADD COLUMN province TEXT;
        TRUNCATE address;
    END IF;
END $$;
