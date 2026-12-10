-- Refresh Gramado/Canela bootstrap recommendations from V21.
-- V21 stored end_recommendation as the day that migration ran plus one year, so those
-- rows fall out of GET /v1/places/recommendations once that date passes.
-- Applied migrations are not edited. Only the seeded google_place_id values are updated,
-- and only when the stored window is still exactly start_recommendation plus one year.
-- A null end, a shorter campaign, and a longer custom window are left alone.
-- status is not changed. Idempotent: after this runs, the end date is today plus 10 years,
-- which is not start plus one year, so a second run updates nothing.
-- Eligibility stays the existing date window. This migration is the data fix.

UPDATE registration.place
SET end_recommendation = CAST((CURRENT_DATE + INTERVAL '10' YEAR) AS DATE)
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
AND start_recommendation IS NOT NULL
AND end_recommendation = CAST((start_recommendation + INTERVAL '1' YEAR) AS DATE);
