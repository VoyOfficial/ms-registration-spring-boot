CREATE TEMP TABLE v47_holder AS
SELECT id
FROM registration.place
WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01';

CREATE TEMP TABLE v47_tree AS
WITH RECURSIVE walk AS (
    SELECT h.id AS root_id,
           h.id AS node_id,
           ARRAY[h.id] AS path
    FROM v47_holder h
    UNION ALL
    SELECT w.root_id,
           p.id,
           w.path || p.id
    FROM walk w
    JOIN registration.place p ON p.merged_into_id = w.node_id
    WHERE NOT (p.id = ANY (w.path))
)
SELECT root_id, node_id
FROM walk;

CREATE TEMP TABLE v47_v21_identity AS
SELECT p.id
FROM registration.place p
WHERE p.origin = 'GOOGLE'
  AND p.name = 'Space Adventure Canela'
  AND p.address = 'Av. Ernani Kroeff Fleck, 960 - Vila Suica, Canela - RS, 95684-180'
  AND p.city = 'Canela'
  AND p.latitude = -29.35963
  AND p.longitude = -50.83543;

CREATE TEMP TABLE v47_seed_candidate AS
SELECT t.root_id, t.node_id AS seed_id
FROM v47_tree t
JOIN registration.place p ON p.id = t.node_id
WHERE p.origin = 'GOOGLE'
  AND (
      p.google_place_id = 'ChIJSpaceAdvCanelaTest01'
      OR (
          p.merged_into_id IS NOT NULL
          AND (p.google_place_id IS NULL OR btrim(p.google_place_id) = '')
      )
  );

CREATE TEMP TABLE v47_root_seed AS
SELECT p.id
FROM v47_holder h
JOIN registration.place p ON p.id = h.id
WHERE p.merged_into_id IS NULL
  AND (
      (
          p.id IN (SELECT id FROM v47_v21_identity)
          AND NOT EXISTS (
              SELECT 1
              FROM v47_tree t
              WHERE t.root_id = h.id
                AND t.node_id <> h.id
                AND t.node_id IN (SELECT id FROM v47_v21_identity)
          )
      )
      OR NOT EXISTS (
          SELECT 1
          FROM registration.place child
          WHERE child.merged_into_id = h.id
      )
  );

CREATE TEMP TABLE v47_seed AS
SELECT id
FROM v47_root_seed
UNION
SELECT h.id
FROM v47_holder h
JOIN registration.place p ON p.id = h.id
WHERE p.merged_into_id IS NOT NULL
  AND h.id IN (SELECT id FROM v47_v21_identity)
UNION
SELECT MIN(matched.id) AS id
FROM v47_tree t
JOIN v47_v21_identity matched ON matched.id = t.node_id
WHERE t.root_id NOT IN (SELECT id FROM v47_root_seed)
  AND t.node_id <> t.root_id
GROUP BY t.root_id
HAVING COUNT(*) = 1
UNION
SELECT MIN(c.seed_id) AS id
FROM v47_seed_candidate c
JOIN registration.place holder ON holder.id = c.root_id
WHERE c.root_id NOT IN (SELECT id FROM v47_root_seed)
  AND holder.id NOT IN (SELECT id FROM v47_v21_identity)
  AND NOT EXISTS (
      SELECT 1
      FROM v47_tree t
      JOIN v47_v21_identity matched ON matched.id = t.node_id
      WHERE t.root_id = c.root_id
        AND t.node_id <> c.root_id
  )
  AND c.seed_id <> c.root_id
GROUP BY c.root_id
HAVING COUNT(*) = 1;

CREATE TEMP TABLE v47_deletable_seed AS
SELECT s.id
FROM v47_seed s
JOIN registration.place p ON p.id = s.id
WHERE p.merged_into_id IS NULL
  AND p.google_place_id = 'ChIJSpaceAdvCanelaTest01'
  AND NOT EXISTS (
      SELECT 1
      FROM registration.place child
      WHERE child.merged_into_id = s.id
  )
  AND NOT EXISTS (
      SELECT 1
      FROM registration.place_source_link link
      WHERE link.place_id = s.id
        AND NOT (
            link.source = 'GOOGLE'
            AND link.external_id = 'ChIJSpaceAdvCanelaTest01'
        )
  );

DELETE FROM registration.place_source_link
WHERE place_id IN (SELECT id FROM v47_deletable_seed);

DELETE FROM registration.place_curation
WHERE place_id IN (SELECT id FROM v47_deletable_seed);

DELETE FROM registration.place_tripadvisor_mapping
WHERE place_id IN (SELECT id FROM v47_deletable_seed);

DELETE FROM registration.place_dedup_candidate
WHERE place_a_id IN (SELECT id FROM v47_deletable_seed)
   OR place_b_id IN (SELECT id FROM v47_deletable_seed)
   OR place_low_id IN (SELECT id FROM v47_deletable_seed)
   OR place_high_id IN (SELECT id FROM v47_deletable_seed);

DELETE FROM registration.place
WHERE id IN (SELECT id FROM v47_deletable_seed);

UPDATE registration.place
SET merged_into_id = NULL
WHERE merged_into_id IN (
    SELECT s.id
    FROM v47_seed s
    JOIN registration.place p ON p.id = s.id
    WHERE s.id NOT IN (SELECT id FROM v47_deletable_seed)
      AND p.merged_into_id IS NULL
);

UPDATE registration.place
SET status = FALSE,
    start_recommendation = NULL,
    end_recommendation = NULL,
    visibility = 'PENDING_REVIEW',
    google_place_id = NULL
WHERE id IN (
    SELECT s.id
    FROM v47_seed s
    WHERE s.id NOT IN (SELECT id FROM v47_deletable_seed)
);

DELETE FROM registration.place_source_link
WHERE source = 'GOOGLE'
  AND external_id = 'ChIJSpaceAdvCanelaTest01';

UPDATE registration.place
SET google_place_id = NULL
WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01';

DROP TABLE v47_deletable_seed;
DROP TABLE v47_seed;
DROP TABLE v47_root_seed;
DROP TABLE v47_seed_candidate;
DROP TABLE v47_v21_identity;
DROP TABLE v47_tree;
DROP TABLE v47_holder;
