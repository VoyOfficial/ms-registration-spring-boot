CREATE TEMP TABLE v47_absorbed_seed AS
SELECT id, merged_into_id
FROM registration.place
WHERE name = 'Space Adventure Canela'
  AND address = 'Av. Ernani Kroeff Fleck, 960 - Vila Suica, Canela - RS, 95684-180'
  AND city = 'Canela'
  AND latitude = -29.35963
  AND longitude = -50.83543
  AND origin = 'GOOGLE'
  AND merged_into_id IS NOT NULL
  AND (google_place_id IS NULL OR btrim(google_place_id) = '');

CREATE TEMP TABLE v47_seed_place AS
SELECT id
FROM v47_absorbed_seed
UNION
SELECT p.id
FROM registration.place p
WHERE p.google_place_id = 'ChIJSpaceAdvCanelaTest01'
  AND p.merged_into_id IS NULL
  AND NOT EXISTS (
      SELECT 1
      FROM v47_absorbed_seed absorbed
      WHERE absorbed.merged_into_id = p.id
  );

CREATE TEMP TABLE v47_unmerged_child AS
SELECT id
FROM registration.place
WHERE merged_into_id IN (SELECT id FROM v47_seed_place);

UPDATE registration.place_source_link link
SET place_id = target.child_id
FROM (SELECT MIN(id) AS child_id FROM v47_unmerged_child) target
WHERE link.place_id IN (SELECT id FROM v47_seed_place)
  AND NOT (
      link.source = 'GOOGLE'
      AND link.external_id = 'ChIJSpaceAdvCanelaTest01'
  )
  AND target.child_id IS NOT NULL;

UPDATE registration.place_tripadvisor_mapping mapping
SET place_id = target.child_id
FROM (SELECT MIN(id) AS child_id FROM v47_unmerged_child) target
WHERE mapping.place_id IN (SELECT id FROM v47_seed_place)
  AND target.child_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1
      FROM registration.place_tripadvisor_mapping existing
      WHERE existing.place_id = target.child_id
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

DROP TABLE v47_unmerged_child;
DROP TABLE v47_seed_place;
DROP TABLE v47_absorbed_seed;
