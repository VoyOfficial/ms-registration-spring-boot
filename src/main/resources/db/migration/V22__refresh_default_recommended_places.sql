-- Refresh Gramado/Canela bootstrap recommendations from V21.
-- V21 stored end_recommendation as the day that migration ran plus one year, so those
-- rows fall out of GET /v1/places/recommendations once that date passes.
-- Applied migrations are not edited. Only the seeded google_place_id values are updated,
-- and only when the window is missing or still the original one-year seed (366 days
-- covers a calendar year plus a leap day). A longer custom window is left alone,
-- including one that has already ended. status is not changed: hide a place with
-- status = false. Idempotent: after this runs, end_recommendation is about ten years
-- out, which is outside the 366-day predicate, so a second run updates nothing.
-- GetRecommendedPlacesService keeps the same catalog visible if a seed window lapses again.

UPDATE registration.place
SET end_recommendation = (CURRENT_DATE + INTERVAL '10 years')::date
WHERE google_place_id IN (
    'ChIJsdUuyRc1GZURg7Hy1kfaAeU',
    'ChIJkT12uPczGZURcExGzF48AoI',
    'ChIJoW5_xxs2GZURGyI9uVrtAeY',
    'ChIJWzOwRXM1GZURgCqEqfAbAiE',
    'ChIJpQLdRlMzGZURHGysIJMbi3I',
    'ChIJIYpuLR8xGZURIDT2A5S6Vog',
    'ChIJ-ZdZYBc1GZURaaRRs7WmIAg',
    'ChIJc9xQaBk1GZURAzZGz7paAeQ',
    'ChIJYZJhix41GZURPZQ1hcAfIIo',
    'ChIJCXYmbCY1GZURMMaJctqNAgQ',
    'ChIJSpaceAdvCanelaTest01'
)
AND (
    end_recommendation IS NULL
    OR end_recommendation <= (COALESCE(start_recommendation, CURRENT_DATE) + INTERVAL '366 days')::date
);
