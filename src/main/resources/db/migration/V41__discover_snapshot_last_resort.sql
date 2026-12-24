ALTER TABLE registration.discover_snapshot
    ALTER COLUMN expires_at TYPE timestamptz
    USING expires_at AT TIME ZONE 'UTC';

ALTER TABLE registration.discover_snapshot
    ADD COLUMN last_resort_ids text NOT NULL DEFAULT '';
