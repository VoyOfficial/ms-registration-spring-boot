ALTER TABLE registration.place_tripadvisor_mapping
    DROP CONSTRAINT IF EXISTS chk_place_tripadvisor_mapping_origin;

ALTER TABLE registration.place_tripadvisor_mapping
    ADD CONSTRAINT chk_place_tripadvisor_mapping_origin
        CHECK (origin IN ('OSM', 'FSQ_OS', 'CADASTUR', 'CURATOR', 'GOOGLE'));
