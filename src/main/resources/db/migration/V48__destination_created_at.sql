ALTER TABLE registration.destination
    ADD COLUMN IF NOT EXISTS created_at timestamp NOT NULL DEFAULT NOW();
