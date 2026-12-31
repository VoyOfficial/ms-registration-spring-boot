UPDATE registration.place
SET merged_into_id = NULL
WHERE merged_into_id IN (
    SELECT id FROM registration.place WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01'
);

DELETE FROM registration.place_source_link
WHERE place_id IN (
    SELECT id FROM registration.place WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01'
);

DELETE FROM registration.place_curation
WHERE place_id IN (
    SELECT id FROM registration.place WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01'
);

DELETE FROM registration.place_tripadvisor_mapping
WHERE place_id IN (
    SELECT id FROM registration.place WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01'
);

DELETE FROM registration.place_dedup_candidate
WHERE place_a_id IN (
    SELECT id FROM registration.place WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01'
)
OR place_b_id IN (
    SELECT id FROM registration.place WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01'
)
OR place_low_id IN (
    SELECT id FROM registration.place WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01'
)
OR place_high_id IN (
    SELECT id FROM registration.place WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01'
);

DELETE FROM registration.place
WHERE google_place_id = 'ChIJSpaceAdvCanelaTest01';
