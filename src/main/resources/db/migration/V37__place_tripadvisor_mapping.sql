CREATE TABLE IF NOT EXISTS registration.place_tripadvisor_mapping
(
    place_id                 bigint       NOT NULL,
    tripadvisor_location_id  varchar(64)  NOT NULL,
    origin                   varchar(20)  NOT NULL,
    updated_at               timestamp    NOT NULL DEFAULT NOW(),
    PRIMARY KEY (place_id),
    CONSTRAINT fk_place_tripadvisor_mapping_place
        FOREIGN KEY (place_id) REFERENCES registration.place (id),
    CONSTRAINT chk_place_tripadvisor_mapping_origin
        CHECK (origin IN ('OSM', 'FSQ_OS', 'CURATOR', 'GOOGLE'))
);
