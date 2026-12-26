-- FTW-278: "It was me" keeps the name and the reason in the alert. It can run many times.
ALTER TABLE alert
    ADD COLUMN IF NOT EXISTS answered_by VARCHAR(150),
    ADD COLUMN IF NOT EXISTS answer VARCHAR(200);
