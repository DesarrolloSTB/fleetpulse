-- FTW-369: a vehicle can have several owners. Moves the owner of each vehicle to its own table.
-- Safe to run again. The trigger of the phones of the owners is in schema.sql, which runs after this file.
CREATE TABLE IF NOT EXISTS vehicle_owner (
    vehicle_id UUID NOT NULL REFERENCES vehicle (id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES user_profile (id) ON DELETE CASCADE,
    PRIMARY KEY (vehicle_id, user_id)
);

DO $$
BEGIN
    IF EXISTS (SELECT FROM information_schema.columns
               WHERE table_schema = 'public' AND table_name = 'vehicle' AND column_name = 'owner_id') THEN
        INSERT INTO vehicle_owner (vehicle_id, user_id)
        SELECT id, owner_id FROM vehicle WHERE owner_id IS NOT NULL
        ON CONFLICT DO NOTHING;
        -- It reads owner_id. upgrade-sprint-4.sql and schema.sql create it again for the driver only.
        DROP TRIGGER IF EXISTS revoke_reassigned_phone ON vehicle;
        ALTER TABLE vehicle DROP COLUMN owner_id;
    END IF;
END $$;
