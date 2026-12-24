ALTER TABLE registration.tourist_hotspot
    ADD COLUMN IF NOT EXISTS source varchar(20) NOT NULL DEFAULT 'MANUAL';

ALTER TABLE registration.tourist_hotspot
    DROP CONSTRAINT IF EXISTS chk_tourist_hotspot_source;

ALTER TABLE registration.tourist_hotspot
    ADD CONSTRAINT chk_tourist_hotspot_source CHECK (source IN ('OSM_DERIVED', 'MANUAL'));
