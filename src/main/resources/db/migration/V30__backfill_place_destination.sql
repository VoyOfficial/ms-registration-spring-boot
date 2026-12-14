UPDATE registration.place AS place
SET destination_id = destination.id
FROM registration.destination AS destination
WHERE place.destination_id IS NULL
  AND destination.slug = 'gramado-canela'
  AND place.latitude BETWEEN -29.58 AND -29.17
  AND place.longitude BETWEEN -51.08 AND -50.67;
