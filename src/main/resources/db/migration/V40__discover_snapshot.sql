CREATE TABLE registration.discover_snapshot (
    id varchar(64) NOT NULL,
    place_ids text NOT NULL,
    expires_at timestamp NOT NULL,
    PRIMARY KEY (id)
);

CREATE INDEX idx_discover_snapshot_expires_at
    ON registration.discover_snapshot (expires_at);
