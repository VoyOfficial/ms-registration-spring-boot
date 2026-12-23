CREATE TEMP TABLE merged_google_moves AS
SELECT DISTINCT ON (survivor.id)
       absorbed.id AS absorbed_id,
       survivor.id AS survivor_id,
       absorbed.google_place_id AS google_place_id
FROM registration.place absorbed
JOIN registration.place survivor ON survivor.id = absorbed.merged_into_id
WHERE absorbed.merged_into_id IS NOT NULL
  AND absorbed.google_place_id IS NOT NULL
  AND btrim(absorbed.google_place_id) <> ''
  AND (survivor.google_place_id IS NULL OR btrim(survivor.google_place_id) = '')
ORDER BY survivor.id, absorbed.id;

UPDATE registration.place absorbed
SET google_place_id = NULL
FROM merged_google_moves moves
WHERE absorbed.id = moves.absorbed_id;

UPDATE registration.place survivor
SET google_place_id = moves.google_place_id
FROM merged_google_moves moves
WHERE survivor.id = moves.survivor_id;

DROP TABLE merged_google_moves;
