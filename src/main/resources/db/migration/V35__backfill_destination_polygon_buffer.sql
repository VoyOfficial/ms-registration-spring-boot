CREATE OR REPLACE FUNCTION registration.destination_contains(
    geojson text,
    latitude double precision,
    longitude double precision,
    buffer_km double precision
) RETURNS boolean
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    ring_lat double precision[] := ARRAY[]::double precision[];
    ring_lon double precision[] := ARRAY[]::double precision[];
    pair text[];
    n integer;
    i integer;
    prev integer;
    inside boolean := false;
    lat_i double precision;
    lon_i double precision;
    lat_j double precision;
    lon_j double precision;
    intersect_lon double precision;
    meters_per_degree_lat constant double precision := 111320;
    meters_per_degree_lon double precision;
    ax double precision;
    ay double precision;
    bx double precision;
    seg_by double precision;
    dx double precision;
    dy double precision;
    length_sq double precision;
    t double precision;
    px double precision;
    py double precision;
    best double precision := 1e18;
    segment double precision;
BEGIN
    IF geojson IS NULL OR latitude IS NULL OR longitude IS NULL THEN
        RETURN false;
    END IF;

    FOR pair IN
        SELECT regexp_matches(geojson, '\[\s*(-?[0-9]+(?:\.[0-9]+)?)\s*,\s*(-?[0-9]+(?:\.[0-9]+)?)\s*\]', 'g')
    LOOP
        ring_lon := ring_lon || pair[1]::double precision;
        ring_lat := ring_lat || pair[2]::double precision;
    END LOOP;

    n := COALESCE(array_length(ring_lat, 1), 0);
    IF n > 1 AND ring_lat[1] = ring_lat[n] AND ring_lon[1] = ring_lon[n] THEN
        n := n - 1;
    END IF;
    IF n < 3 THEN
        RETURN false;
    END IF;

    prev := n;
    FOR i IN 1..n LOOP
        lat_i := ring_lat[i];
        lon_i := ring_lon[i];
        lat_j := ring_lat[prev];
        lon_j := ring_lon[prev];
        IF (lat_i > latitude) <> (lat_j > latitude) THEN
            intersect_lon := (lon_j - lon_i) * (latitude - lat_i) / NULLIF(lat_j - lat_i, 0) + lon_i;
            IF longitude < intersect_lon THEN
                inside := NOT inside;
            END IF;
        END IF;
        prev := i;
    END LOOP;

    IF inside THEN
        RETURN true;
    END IF;
    IF buffer_km IS NULL OR buffer_km <= 0 THEN
        RETURN false;
    END IF;

    meters_per_degree_lon := meters_per_degree_lat * cos(radians(latitude));
    prev := n;
    FOR i IN 1..n LOOP
        ax := (ring_lon[prev] - longitude) * meters_per_degree_lon;
        ay := (ring_lat[prev] - latitude) * meters_per_degree_lat;
        bx := (ring_lon[i] - longitude) * meters_per_degree_lon;
        seg_by := (ring_lat[i] - latitude) * meters_per_degree_lat;
        dx := bx - ax;
        dy := seg_by - ay;
        length_sq := dx * dx + dy * dy;
        IF length_sq = 0 THEN
            t := 0;
        ELSE
            t := GREATEST(0, LEAST(1, -((ax * dx) + (ay * dy)) / length_sq));
        END IF;
        px := ax + t * dx;
        py := ay + t * dy;
        segment := sqrt(px * px + py * py) / 1000;
        IF segment < best THEN
            best := segment;
        END IF;
        prev := i;
    END LOOP;

    RETURN best <= buffer_km;
END;
$$;

UPDATE registration.place AS place
SET destination_id = NULL
WHERE place.destination_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1
      FROM registration.destination AS destination
      WHERE destination.id = place.destination_id
        AND registration.destination_contains(
            destination.polygon_geojson,
            place.latitude,
            place.longitude,
            COALESCE(destination.buffer_km, 3)
        )
  );

UPDATE registration.place AS place
SET destination_id = destination.id
FROM registration.destination AS destination
WHERE place.destination_id IS NULL
  AND destination.polygon_geojson IS NOT NULL
  AND registration.destination_contains(
      destination.polygon_geojson,
      place.latitude,
      place.longitude,
      COALESCE(destination.buffer_km, 3)
  );
