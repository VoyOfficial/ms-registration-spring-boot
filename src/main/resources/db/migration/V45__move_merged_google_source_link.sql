WITH RECURSIVE walk AS (
    SELECT absorbed.id AS absorbed_id,
           absorbed.merged_into_id AS current_id,
           ARRAY[absorbed.id] AS path
    FROM registration.place absorbed
    WHERE absorbed.merged_into_id IS NOT NULL
    UNION ALL
    SELECT walk.absorbed_id,
           parent.merged_into_id,
           walk.path || parent.id
    FROM walk
    JOIN registration.place parent ON parent.id = walk.current_id
    WHERE parent.merged_into_id IS NOT NULL
      AND NOT (parent.id = ANY (walk.path))
      AND NOT (parent.merged_into_id = ANY (walk.path))
),
resolved AS (
    SELECT walk.absorbed_id,
           walk.current_id AS survivor_id
    FROM walk
    JOIN registration.place survivor ON survivor.id = walk.current_id
    WHERE survivor.merged_into_id IS NULL
)
UPDATE registration.place_source_link link
SET place_id = resolved.survivor_id
FROM resolved
JOIN registration.place survivor ON survivor.id = resolved.survivor_id
WHERE link.place_id = resolved.absorbed_id
  AND link.source = 'GOOGLE'
  AND survivor.google_place_id IS NOT NULL
  AND link.external_id = survivor.google_place_id
  AND link.place_id <> resolved.survivor_id;
