UPDATE registration.place AS place
SET destination_id = NULL
WHERE place.destination_id IS NOT NULL;

UPDATE registration.place AS place
SET destination_id = destination.id
FROM registration.destination AS destination
WHERE place.destination_id IS NULL
  AND destination.polygon_geojson IS NOT NULL
  AND place.latitude BETWEEN -29.577 AND -29.173
  AND place.longitude BETWEEN -51.081 AND -50.669
  AND destination.slug = 'gramado-canela';
