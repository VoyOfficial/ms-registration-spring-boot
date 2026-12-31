CREATE TABLE registration.search_snapshot (
    id varchar(64) NOT NULL,
    place_ids text NOT NULL,
    expires_at timestamptz NOT NULL,
    PRIMARY KEY (id)
);

CREATE INDEX idx_search_snapshot_expires_at
    ON registration.search_snapshot (expires_at);
