INSERT INTO registration.destination (
    slug, name, centroid_latitude, centroid_longitude, polygon_geojson, buffer_km, default_radius_km)
SELECT 'gramado-canela',
       'Gramado e Canela',
       -29.378,
       -50.875,
       '{"type":"Polygon","coordinates":[[[-51.05,-29.55],[-50.70,-29.55],[-50.70,-29.20],[-51.05,-29.20],[-51.05,-29.55]]]}',
       3,
       10
WHERE NOT EXISTS (SELECT 1 FROM registration.destination WHERE slug = 'gramado-canela');

INSERT INTO registration.destination_quota (destination_id, daily_google_calls, peak_multiplier)
SELECT id, 150, 2.5
FROM registration.destination
WHERE slug = 'gramado-canela'
  AND NOT EXISTS (
    SELECT 1
    FROM registration.destination_quota quota
    WHERE quota.destination_id = registration.destination.id
);

INSERT INTO registration.destination_peak_period (destination_id, name, start_month, start_day, end_month, end_day)
SELECT id, 'natal-luz', 12, 1, 12, 31
FROM registration.destination
WHERE slug = 'gramado-canela'
  AND NOT EXISTS (
    SELECT 1 FROM registration.destination_peak_period period
    WHERE period.destination_id = registration.destination.id AND period.name = 'natal-luz'
);

INSERT INTO registration.destination_peak_period (destination_id, name, start_month, start_day, end_month, end_day)
SELECT id, 'julho', 7, 1, 7, 31
FROM registration.destination
WHERE slug = 'gramado-canela'
  AND NOT EXISTS (
    SELECT 1 FROM registration.destination_peak_period period
    WHERE period.destination_id = registration.destination.id AND period.name = 'julho'
);

INSERT INTO registration.destination_peak_period (destination_id, name, start_month, start_day, end_month, end_day)
SELECT id, 'feriados-prolongados', 4, 18, 4, 21
FROM registration.destination
WHERE slug = 'gramado-canela'
  AND NOT EXISTS (
    SELECT 1 FROM registration.destination_peak_period period
    WHERE period.destination_id = registration.destination.id AND period.name = 'feriados-prolongados'
);
