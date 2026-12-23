# Tasks: V2 nearby local-first — decisões de 21/12/2026

**Input**: `specs/67-v2-nearby-local-first/plan.md`, `checks.md`

**Tests**: obrigatórios; Postgres + Flyway (`voy_nearby_v2_it`). Sem repositório em memória e sem prova só com Mockito para os ITs pedidos.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

- [x] T001 Add Flyway `src/main/resources/db/migration/V36__tourist_hotspot_source.sql` (`source` OSM_DERIVED/MANUAL, default MANUAL, no hotspot seed)
- [x] T002 Add Flyway `src/main/resources/db/migration/V37__place_tripadvisor_mapping.sql` (`place_tripadvisor_mapping`)
- [x] T003 [P] Add native fixtures under `src/test/resources/opendata/` (OSM Overpass/GeoJSON, FSQ OS native JSON, Cadastur CSV)

## Phase 2: Foundational

- [x] T004 Extend `OpenPlaceRecord` with `chain` and `tripadvisorLocationId` in `src/main/java/br/voy/domain/entity/OpenPlaceRecord.java`
- [x] T005 Extend `TouristHotspot` with `source` in `src/main/java/br/voy/domain/entity/TouristHotspot.java` and JPA mapping
- [x] T006 Add `TripadvisorMapping` + `TripadvisorMappingRepository` and relational implementation
- [x] T007 Extend `TouristHotspotRepository` with save / delete OSM_DERIVED by destination

## Phase 3: US1 Automatic tourist zones

- [x] T008 [US1] Implement `TouristHotspotDerivationService` (OSM tourism categories, single-link 300 m, center/radius/weight/name)
- [x] T009 [US1] Implement `TouristHotspotDerivationJob` with cron `voy.jobs.tourist-hotspot.cron` default `0 45 4 * * *`
- [x] T010 [US1] Write `TouristHotspotDerivationIT` (2 zones, idempotent re-run, MANUAL untouched, recompute marks `em_observacao`)
- [x] T011 [US1] Update job scheduling tests from 7 to 8 jobs

## Phase 4: US2 Tripadvisor mapping

- [x] T012 [US2] Fill mapping on ingest from OSM/FSQ tripadvisor refs; curator correction must win on re-ingest
- [x] T013 [US2] `GoogleFallbackService` reads the mapping table; skip Tripadvisor when unmapped
- [x] T014 [US2] `PUT /v1/curators/places/{placeId}/tripadvisor-mapping` with 401/403/404/422
- [x] T015 [US2] Write `TripadvisorMappingIT` on migrated Postgres

## Phase 5: US3 Native source adapters

- [x] T016 [P] [US3] `OsmExtractAdapter` converts Overpass JSON, GeoJSON, simplified JSON (and PBF when the file is PBF)
- [x] T017 [P] [US3] `FsqOsPlacesAdapter` converts native JSON (`fsq_place_id`, `chains`) and simplified JSON (and Parquet when the file is Parquet)
- [x] T018 [P] [US3] `CadasturAdapter` converts CSV and simplified JSON; chain always false
- [x] T019 [US3] Write `NativeOpenDataAdapterTest` from the small native fixtures
- [x] T020 [US3] Keep simplified JSON fixtures working for `NearbyV2OpenDataIngestPostgresTest`

## Phase 6: US4 Coverage seal with one source

- [x] T021 [US4] `CoverageReportService.measured` stamps when any one of OSM/FSQ_OS/CADASTUR has rate > 0
- [x] T022 [US4] Write `CoverageSealOneSourcePostgresTest`

## Phase 7: US5 is_chain at ingestion

- [x] T023 [US5] Persist `is_chain` in `OpenDataIngestionService` from adapter `chain`; Cadastur false; curator path never sets it
- [x] T024 [US5] Write `IsChainIngestionPostgresTest` and keep hidden/value using `is_chain`

## Phase 8: Polish

- [x] T025 Update `V2SchemaMigrationTest` to V37; OpenAPI on the new curator endpoint; i18n if needed
- [x] T026 Run `./mvnw clean verify` with IT_DATASOURCE_* and keep Surefire/Failsafe green

## Phase 9: Round 8 fallback bounds

- [x] T027 Point `TripadvisorApiClient` at Terra (`X-API-Key`, `/locations/{id}?version=1`)
- [x] T028 Keep V1 Google timeouts at 5s/10s/1 retry and give V2 fallback 2s/3s/0 retries
- [x] T029 Bound the whole fallback path to `voy.places.fallback.timeout-ms` (5000) with an 8-thread Google pool
- [x] T030 Fetch first-page last-resort photos inside the remaining budget
- [x] T031 Fill blank `principal_photo` / `google_types` on upsert and persist the closed flag on revalidation
- [x] T032 Add Flyway `V42__place_photos_unique_reference.sql`
- [x] T033 Implement mock `getNearbyPlacesWithoutPhotos` and `fetchListPhoto`
- [x] T034 Align plan/checks/tasks with Terra, V42 and the round 8 proofs

## Phase 10: Round 9 page photos, reopen and score clear

- [x] T035 Fetch last-resort list photos only for current-page rows after sort and pagination
- [x] T036 Clear LocalScore on recompute when persistable signals disappear
- [x] T037 Write Google's current closed status on revalidation and upsert so places can reopen
- [x] T038 Round only the final normalized LocalScore and keep the 450 peak cap
- [x] T039 Align plan/checks/tasks with the round 9 proofs

## Phase 11: Round 10 unknown closed status and closed fallback matches

- [x] T040 Keep a stored `permanently_closed` when Google omits the status on enrichment, revalidation and upsert
- [x] T041 Close a matching open row when fallback returns a closed hit, including own-base name and coordinate matches
- [x] T042 Skip persist for brand-new closed fallback hits and drop closed matches from the discover response
- [x] T043 Align plan/checks/tasks with the round 10 proofs

## Phase 12: Round 11 own-base match and stored Google id

- [x] T044 Skip own-base matches whose `google_place_id` or Google source link already points at another id
- [x] T045 Among same-name own-base rows within 50 m, pick the closest and break a tie with the lower id
- [x] T046 Keep a stored `google_place_id` when upsert receives a different id
- [x] T047 Reload discover rows in bulk with `findPlacesByIds` after fallback
- [x] T048 Prove the negative Postgres cases for skip, closest, tie, and stored Google id
- [x] T049 Align plan/checks/tasks with the round 11 proofs

## Phase 13: Round 12 unpublished own-base match and batched Google links

- [x] T050 Skip own-base matches whose visibility is set and is not `PUBLISHED`, including `PENDING_REVIEW`; treat null visibility as published
- [x] T051 Load candidate Google links in one `findByPlaceIds` batch
- [x] T052 Prove a published twin is chosen over a closer `PENDING_REVIEW` twin, and that a null-visibility own-base row still matches
- [x] T053 Align plan/checks/tasks with the round 12 proofs

## Phase 14: Round 13 merged survivor and shared matcher

- [x] T054 Follow `merged_into_id` to the published survivor in `findExisting` and curation, with a cycle guard
- [x] T055 Move `google_place_id` from the absorbed row to the survivor after flushing the absorbed row
- [x] T056 Add Flyway `V43__move_merged_google_place_id.sql`
- [x] T057 Share `OwnBasePlaceMatcher` between persist and curation
- [x] T058 Align plan/checks/tasks with the round 13 proofs

## Phase 15: Round 14 V43 proof, chain repair and unpublished Google holder

- [x] T059 Prove V43 on migrated Postgres, including uniqueness and a second run
- [x] T060 Add Flyway `V44__move_chained_merged_google_place_id.sql` for merge chains
- [x] T061 Keep an unmerged unpublished Google holder on exact lookup and never insert a duplicate `google_place_id`
- [x] T062 Align plan/checks/tasks with the round 14 proofs

## Phase 16: Independent round 14 Postgres proofs

- [x] T063 Prove merged Google holder conflict, published survivor follow, expired Google filters, bounded matcher query and reingest on the survivor against migrated Postgres
- [x] T064 Prove V1 page 2 drops a hidden pending Google id and V45 moves a chained Google source link

## Phase 17: Independent round 15 Postgres proofs

- [x] T065 Prove curator source-link conflict returns 409 with the i18n message on migrated Postgres
- [x] T066 Prove curator Tripadvisor mapping returns 404 when the published survivor is missing
- [x] T067 Prove recompute persists the hotspot signal at full precision

## Phase 18: Round 16 discover cap, clip, fold and sync parse

- [x] T068 Keep discover page one at 200 when the snapshot store is at cap
- [x] T069 Clip Google fallback name and address before open and closed matching
- [x] T070 Fold non-Latin place names and load own-base candidates without a name filter
- [x] T071 Parse Cadastur once per scheduled sync and map missing place/destination to 404
- [x] T072 Align plan/checks/tasks with the round 16 proofs

## Dependencies

- Phase 2 after Phase 1
- US1–US5 after Phase 2
- US2 mapping fill depends on US3 adapters emitting tripadvisor refs
- US5 depends on US3 adapters emitting chain
- Polish after all stories
- Round 8 after polish
- Round 9 after round 8
- Round 10 after round 9
- Round 11 after round 10
- Round 12 after round 11
- Round 13 after round 12
- Round 14 after round 13
- Independent round 14 proofs after round 14
- Independent round 15 proofs after round 15
- Round 16 after independent round 15

## Parallel opportunities

- T003 with T001/T002
- T016, T017, T018 after T004
- US1 and US4 after foundational schema

## Implementation strategy

Schema and contract first, then adapters, then ingest side effects (chain + mapping), then hotspot job, then coverage rule, then ITs, then `./mvnw clean verify`.
