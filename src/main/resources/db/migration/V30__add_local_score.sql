ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS local_score NUMERIC(4, 3);
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS local_score_signals VARCHAR(2000);
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS local_score_updated_at TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_place_visibility_lat_lon
    ON registration.place (visibility, latitude, longitude);
