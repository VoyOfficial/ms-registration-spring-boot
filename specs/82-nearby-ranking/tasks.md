# Tasks: Nearby usa o ranking local-first (Issue #82)

**Input**: `specs/82-nearby-ranking/plan.md`, `specs/82-nearby-ranking/checks.md`

**Prerequisites**: plan.md (required). Lean plan: no `spec.md`. Stories below map Criteria 1–13.

**Tests**: Required. ITs against Flyway-migrated Postgres (`IT_DATASOURCE_*`). Mockito-only does not close the issue.

**Organization**: Setup → foundational token/flag → user stories → polish.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

- [X] T001 Confirm branch `fix/82-nearby-ranking` and Postgres IT env (`IT_DATASOURCE_URL`, `IT_DATASOURCE_NO_ADMIN_URL`, `IT_DATASOURCE_USERNAME`, `IT_DATASOURCE_PASSWORD`)
- [X] T002 [P] Keep `src/test/resources/application.yaml` `voy.places.v2.nearby-enabled: false`
- [X] T003 [P] Do not edit Flyway migrations under `src/main/resources/db/migration/`

## Phase 2: Foundational

- [X] T004 Extend `src/main/java/br/voy/domain/utils/NearbyPaginationToken.java` with VERSION 3 local-order cursor (`placeId` + `googlePlaceId`); VERSION 2 encode/decode stays the default overload
- [X] T005 Decode VERSION 2 as invalid when local ranking is on; VERSION 2 round-trip remains valid when ranking is off in `NearbyPaginationToken.java`
- [X] T006 Wire `@Value("${voy.places.v2.nearby-enabled:true}")` on `src/main/java/br/voy/domain/service/GetNearbyPlacesService.java` with Java field default `false` for `@InjectMocks`
- [X] T007 Inject `LocalRelevanceComparator` and `LocalScoreSignalsPort` into `GetNearbyPlacesService.java` without editing those types

## Phase 3: User Story 1 - Local ranking on nearby (P1) 🎯 MVP

**Goal**: `GET /v1/places` orders by `LocalRelevanceComparator` when the flag is on.

**Independent Test**: `NearbyLocalRankingHttpPostgresTest#localGroupsOutrankDistanceOrder`

- [X] T008 [P] [US1] Unit test four comparator groups and flag-off distance order in `src/test/java/br/voy/domain/service/GetNearbyPlacesLocalRankingTest.java`
- [X] T009 [US1] Sort snapshot and pending Google places with `LocalRelevanceComparator` in `GetNearbyPlacesService.java` when the flag is on
- [X] T010 [US1] Keep distance, id, `googlePlaceId` order in `GetNearbyPlacesService.java` when the flag is off
- [X] T011 [US1] HTTP Postgres IT `localGroupsOutrankDistanceOrder` and `fartherLocalOutranksCloserNonLocal` in `src/test/java/br/voy/application/controller/NearbyLocalRankingHttpPostgresTest.java`

## Phase 4: User Story 2 - V2 fields on nearby response (P1)

**Goal**: Nearby JSON keeps `origin`, `isLocal`, `inObservation`, `lastResort` from the domain `Place`.

**Independent Test**: `NearbyLocalRankingHttpPostgresTest#nearbyResponseKeepsLocalAndOrigin`

- [X] T012 [US2] Preserve V2 fields in `normalizePlace` in `GetNearbyPlacesService.java` (`lastResort` is the domain value, not the discover overlay)
- [X] T013 [US2] HTTP Postgres IT `nearbyResponseKeepsLocalAndOrigin` in `NearbyLocalRankingHttpPostgresTest.java`

## Phase 5: User Story 3 - V1 contract and local-order pagination (P1)

**Goal**: 5 km default, page of 20, token 400, page 2 follows local order, VERSION 2 token is 400 when ranking is on.

**Independent Test**: `NearbyLocalRankingHttpPostgresTest#secondPageContinuesLocalOrder`

- [X] T014 [US3] When ranking is on, `isAfter` follows the ranked snapshot and the cursor stores the last snapshot `placeId`/`googlePlaceId` in `GetNearbyPlacesService.java`
- [X] T015 [US3] Encode/decode VERSION 3 from `GetNearbyPlacesService.java` when ranking is on
- [X] T016 [P] [US3] Token tests in `src/test/java/br/voy/domain/utils/NearbyPaginationTokenTest.java` for VERSION 3 round-trip, VERSION 2 rejected when ranking on, VERSION 2 accepted when ranking off
- [X] T017 [US3] HTTP ITs `secondPageContinuesLocalOrder`, `oldDistanceTokenIs400WhenRankingOn`, `invalidTokenStays400AndFiveKmDefaultHolds` in `NearbyLocalRankingHttpPostgresTest.java` with a fixture whose local order differs from distance order and a full first page of 20
- [X] T018 [US3] Empty first page stays 200 with `places: []` in `NearbyLocalRankingHttpPostgresTest.java`
- [X] T019 [US3] Extend `src/test/java/br/voy/application/controller/NearbyV2V1FlagHttpPostgresTest.java` so flag-on keeps V1 contract and local order when scores differ

## Phase 6: User Story 4 - Flag default and kill switch (P2)

**Goal**: Production yaml default true with `${VOY_PLACES_V2_NEARBY_ENABLED:true}`; test yaml false; README row.

**Independent Test**: `NearbyRankingFlagConfigTest`

- [X] T020 [US4] Set production default in `src/main/resources/application.yaml`
- [X] T021 [P] [US4] Add `src/test/java/br/voy/application/controller/NearbyRankingFlagConfigTest.java` reading both yaml files
- [X] T022 [P] [US4] Add `VOY_PLACES_V2_NEARBY_ENABLED` to `README.md`

## Phase 7: User Story 5 - Google fill reordered (P2)

**Goal**: Incomplete page still calls V1 Google; hits follow local order; hard exclusions still drop closed hits.

**Independent Test**: `NearbyLocalRankingHttpPostgresTest#googleFillIsReorderedByLocalRelevance`

- [X] T023 [US5] Re-sort Google fill with the same comparator in `GetNearbyPlacesService.java`
- [X] T024 [US5] Flag-on HTTP+Flyway IT `googleFillIsReorderedByLocalRelevance` in `NearbyLocalRankingHttpPostgresTest.java`

## Phase 8: Polish

- [X] T025 [P] Update OpenAPI summary/description of `GET /v1/places` in `src/main/java/br/voy/application/controller/PlaceController.java`
- [X] T026 [P] Write `docs/changes/2026-12-31-nearby-local-ranking.md`
- [X] T027 Keep `GetNearbyPlacesServiceTest` and `HardExclusionListsTest` green with flag default false
- [X] T028 Run `./mvnw clean verify` with `IT_DATASOURCE_*`
- [X] T029 Confirm no edits to `LocalScoreCalculator`, `LocalRelevanceComparator`, `HardExclusionPolicy`, `DiscoverPlacesService`, jobs, or migrations

## Dependencies

- Phase 2 blocks all stories
- US1 before US3 pagination (cursor depends on ranked snapshot)
- US2 can proceed after T006
- US5 depends on T009
- Polish after US1–US5

## Parallel opportunities

- T002 / T003
- T008 with T016 after T004
- T021 / T022 after T020
- T025 / T026

## Implementation strategy

MVP: Phase 2 + US1 + US2. Then pagination, flag docs, Google fill, `./mvnw clean verify`.
