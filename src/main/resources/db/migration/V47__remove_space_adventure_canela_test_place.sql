CREATE TEMP TABLE v47_seed_place AS
SELECT id
FROM registration.place
WHERE name = 'Space Adventure Canela'
  AND address = 'Av. Ernani Kroeff Fleck, 960 - Vila Suica, Canela - RS, 95684-180'
  AND city = 'Canela'
  AND latitude = -29.35963
  AND longitude = -50.83543
  AND origin = 'GOOGLE'
  AND (
      google_place_id = 'ChIJSpaceAdvCanelaTest01'
      OR (
          merged_into_id IS NOT NULL
          AND (google_place_id IS NULL OR btrim(google_place_id) = '')
      )
  );

UPDATE registration.place
SET merged_into_id = NULL
WHERE merged_into_id IN (SELECT id FROM v47_seed_place);

DELETE FROM registration.place_source_link
WHERE place_id IN (SELECT id FROM v47_seed_place);

DELETE FROM registration.place_curation
WHERE place_id IN (SELECT id FROM v47_seed_place);

DELETE FROM registration.place_tripadvisor_mapping
WHERE place_id IN (SELECT id FROM v47_seed_place);

DELETE FROM registration.place_dedup_candidate
WHERE place_a_id IN (SELECT id FROM v47_seed_place)
   OR place_b_id IN (SELECT id FROM v47_seed_place)
   OR place_low_id IN (SELECT id FROM v47_seed_place)
   OR place_high_id IN (SELECT id FROM v47_seed_place);

DELETE FROM registration.place
WHERE id IN (SELECT id FROM v47_seed_place);

DELETE FROM registration.place_source_link
WHERE source = 'GOOGLE'
  AND external_id = 'ChIJSpaceAdvCanelaTest01';

UPDATE registration.place
SET google_place_id = NULL
WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01';

DROP TABLE v47_seed_place;
