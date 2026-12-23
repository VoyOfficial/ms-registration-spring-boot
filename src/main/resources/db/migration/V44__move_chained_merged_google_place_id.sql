CREATE TEMP TABLE merged_google_chain_moves AS
WITH RECURSIVE walk AS (
    SELECT absorbed.id AS absorbed_id,
           absorbed.merged_into_id AS current_id,
           absorbed.google_place_id AS google_place_id,
           ARRAY[absorbed.id] AS path
    FROM registration.place absorbed
    WHERE absorbed.merged_into_id IS NOT NULL
      AND absorbed.google_place_id IS NOT NULL
      AND btrim(absorbed.google_place_id) <> ''
    UNION ALL
    SELECT walk.absorbed_id,
           parent.merged_into_id,
           walk.google_place_id,
           walk.path || parent.id
    FROM walk
    JOIN registration.place parent ON parent.id = walk.current_id
    WHERE parent.merged_into_id IS NOT NULL
      AND NOT (parent.id = ANY (walk.path))
      AND NOT (parent.merged_into_id = ANY (walk.path))
),
resolved AS (
    SELECT walk.absorbed_id,
           walk.current_id AS survivor_id,
           walk.google_place_id
    FROM walk
    JOIN registration.place survivor ON survivor.id = walk.current_id
    WHERE survivor.merged_into_id IS NULL
      AND (survivor.google_place_id IS NULL OR btrim(survivor.google_place_id) = '')
)
SELECT DISTINCT ON (survivor_id)
       absorbed_id,
       survivor_id,
       google_place_id
FROM resolved
ORDER BY survivor_id, absorbed_id;

UPDATE registration.place absorbed
SET google_place_id = NULL
FROM merged_google_chain_moves moves
WHERE absorbed.id = moves.absorbed_id;

UPDATE registration.place survivor
SET google_place_id = moves.google_place_id
FROM merged_google_chain_moves moves
WHERE survivor.id = moves.survivor_id;

DROP TABLE merged_google_chain_moves;
