CREATE TABLE IF NOT EXISTS registration.curator
(
    id         bigserial NOT NULL,
    user_id    bigint    NOT NULL,
    active     boolean   NOT NULL DEFAULT TRUE,
    created_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_curator_user UNIQUE (user_id),
    CONSTRAINT fk_curator_user FOREIGN KEY (user_id) REFERENCES registration."user" (id)
);

CREATE TABLE IF NOT EXISTS registration.place_curation
(
    id         bigserial    NOT NULL,
    place_id   bigint       NOT NULL,
    curator_id bigint       NOT NULL,
    verdict    varchar(32)  NOT NULL,
    note       varchar(500),
    created_at timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_place_curation_curator_place UNIQUE (place_id, curator_id),
    CONSTRAINT fk_place_curation_place FOREIGN KEY (place_id) REFERENCES registration.place (id),
    CONSTRAINT fk_place_curation_curator FOREIGN KEY (curator_id) REFERENCES registration.curator (id)
);
