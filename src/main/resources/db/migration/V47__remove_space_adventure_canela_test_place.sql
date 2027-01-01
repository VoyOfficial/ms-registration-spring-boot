CREATE TEMP TABLE v47_seed AS
SELECT p.id
FROM registration.place p
WHERE p.google_place_id = 'ChIJSpaceAdvCanelaTest01'
  AND p.merged_into_id IS NULL
  AND p.origin = 'GOOGLE'
  AND p.name = 'Space Adventure Canela'
  AND p.address = 'Av. Ernani Kroeff Fleck, 960 - Vila Suica, Canela - RS, 95684-180'
  AND p.city = 'Canela'
  AND p.latitude = -29.35963
  AND p.longitude = -50.83543
  AND NOT EXISTS (
      SELECT 1
      FROM registration.place child
      WHERE child.merged_into_id = p.id
  )
  AND NOT EXISTS (
      SELECT 1
      FROM registration.place_source_link link
      WHERE link.place_id = p.id
        AND NOT (
            link.source = 'GOOGLE'
            AND link.external_id = 'ChIJSpaceAdvCanelaTest01'
        )
  );

DELETE FROM registration.place_source_link
WHERE place_id IN (SELECT id FROM v47_seed);

DELETE FROM registration.place_curation
WHERE place_id IN (SELECT id FROM v47_seed);

DELETE FROM registration.place_tripadvisor_mapping
WHERE place_id IN (SELECT id FROM v47_seed);

DELETE FROM registration.place_dedup_candidate
WHERE place_a_id IN (SELECT id FROM v47_seed)
   OR place_b_id IN (SELECT id FROM v47_seed)
   OR place_low_id IN (SELECT id FROM v47_seed)
   OR place_high_id IN (SELECT id FROM v47_seed);

DELETE FROM registration.place
WHERE id IN (SELECT id FROM v47_seed);

DELETE FROM registration.place_source_link
WHERE source = 'GOOGLE'
  AND external_id = 'ChIJSpaceAdvCanelaTest01';

UPDATE registration.place
SET google_place_id = NULL
WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01';

DROP TABLE v47_seed;
