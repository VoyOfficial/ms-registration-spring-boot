CREATE TABLE IF NOT EXISTS registration.place_dedup_candidate
(
    id           bigserial     NOT NULL,
    place_a_id   bigint        NOT NULL,
    place_b_id   bigint        NOT NULL,
    place_low_id bigint        NOT NULL,
    place_high_id bigint       NOT NULL,
    score        numeric(4, 3) NOT NULL,
    state        varchar(32)   NOT NULL,
    created_at   timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_by  bigint,
    resolved_at  timestamp,
    PRIMARY KEY (id),
    CONSTRAINT uq_place_dedup_pair UNIQUE (place_low_id, place_high_id),
    CONSTRAINT chk_place_dedup_order CHECK (place_low_id < place_high_id),
    CONSTRAINT fk_place_dedup_a FOREIGN KEY (place_a_id) REFERENCES registration.place (id),
    CONSTRAINT fk_place_dedup_b FOREIGN KEY (place_b_id) REFERENCES registration.place (id)
);
