CREATE TABLE IF NOT EXISTS registration.destination
(
    id                   bigserial       NOT NULL,
    slug                 varchar(80)     NOT NULL,
    name                 varchar(120)    NOT NULL,
    centroid_latitude    double precision,
    centroid_longitude   double precision,
    polygon_geojson      varchar(4000),
    buffer_km            numeric(6, 2)   NOT NULL DEFAULT 3,
    default_radius_km    numeric(6, 2)   NOT NULL DEFAULT 10,
    coverage_verified_at timestamp,
    coverage_rates       varchar(500),
    PRIMARY KEY (id),
    CONSTRAINT uq_destination_slug UNIQUE (slug)
);

CREATE TABLE IF NOT EXISTS registration.destination_quota
(
    id                  bigserial     NOT NULL,
    destination_id      bigint        NOT NULL,
    daily_google_calls  integer       NOT NULL,
    peak_multiplier     numeric(3, 1) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_destination_quota UNIQUE (destination_id),
    CONSTRAINT fk_destination_quota_destination FOREIGN KEY (destination_id) REFERENCES registration.destination (id),
    CONSTRAINT chk_destination_quota_peak CHECK (peak_multiplier >= 2.5 AND peak_multiplier <= 3.0)
);

CREATE TABLE IF NOT EXISTS registration.destination_peak_period
(
    id             bigserial   NOT NULL,
    destination_id bigint      NOT NULL,
    name           varchar(80) NOT NULL,
    start_month    integer     NOT NULL,
    start_day      integer     NOT NULL,
    end_month      integer     NOT NULL,
    end_day        integer     NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_destination_peak_destination FOREIGN KEY (destination_id) REFERENCES registration.destination (id)
);

CREATE TABLE IF NOT EXISTS registration.google_call_usage
(
    id             bigserial NOT NULL,
    destination_id bigint    NOT NULL,
    usage_date     date      NOT NULL,
    calls          integer   NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_google_call_usage UNIQUE (destination_id, usage_date),
    CONSTRAINT fk_google_call_usage_destination FOREIGN KEY (destination_id) REFERENCES registration.destination (id)
);

CREATE TABLE IF NOT EXISTS registration.tourist_hotspot
(
    id             bigserial       NOT NULL,
    destination_id bigint          NOT NULL,
    name           varchar(120)    NOT NULL,
    latitude       double precision NOT NULL,
    longitude      double precision NOT NULL,
    radius_meters  integer         NOT NULL,
    weight         numeric(4, 3)   NOT NULL DEFAULT 1,
    PRIMARY KEY (id),
    CONSTRAINT fk_tourist_hotspot_destination FOREIGN KEY (destination_id) REFERENCES registration.destination (id)
);

ALTER TABLE registration.place
    ADD CONSTRAINT fk_place_destination FOREIGN KEY (destination_id) REFERENCES registration.destination (id);
