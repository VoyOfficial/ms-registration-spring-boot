CREATE TABLE IF NOT EXISTS registration.place_source_link
(
    id          bigserial    NOT NULL,
    place_id    bigint       NOT NULL,
    source      varchar(32)  NOT NULL,
    external_id varchar(255) NOT NULL,
    confidence  numeric(4, 3),
    linked_at   timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_place_source_link_source_external UNIQUE (source, external_id),
    CONSTRAINT fk_place_source_link_place FOREIGN KEY (place_id) REFERENCES registration.place (id)
);

INSERT INTO registration.place_source_link (place_id, source, external_id, linked_at)
SELECT id, 'GOOGLE', google_place_id, CURRENT_TIMESTAMP
FROM registration.place
WHERE google_place_id IS NOT NULL
  AND NOT EXISTS (
    SELECT 1
    FROM registration.place_source_link link
    WHERE link.source = 'GOOGLE'
      AND link.external_id = registration.place.google_place_id
);
