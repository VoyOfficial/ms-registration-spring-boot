# Tasks: Regra local-first no ranking de descoberta (Issue #80)

**Input**: `specs/80-local-first-ranking/plan.md`, `specs/80-local-first-ranking/checks.md`

**Prerequisites**: plan.md (required). Lean feature: no spec.md; user stories come from plan Flow, Surface, Landing and Criteria C1–C14. Decisions D1–D9 are closed.

**Tests**: mandatory. Postgres + Flyway (`IT_DATASOURCE_*`). In-memory repositories and Mockito-only proofs do not close the issue ITs.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 visit/city filter, US2 chain detection, US3 LocalScore provenance, US4 discover ranking, US5 nearby V1 filter, US6 fixtures/docs/verify

## Phase 1: Setup

- [x] T001 Add `voy.places.ranking.chain-name-tokens` default in `src/main/resources/application.yaml` and `src/test/resources/application.yaml`
- [x] T002 [P] Confirm no Flyway file is added; V1–V46 stay untouched

## Phase 2: Foundational

- [x] T003 Create `src/main/java/br/voy/domain/service/VisitPlacePolicy.java` (non-visit types, untyped rows, city by `place.city` / types; destination name optional; FSQ breadcrumb counts visit on any segment, lodging wins)
- [x] T004 [P] Create `src/main/java/br/voy/domain/service/ChainPlaceDetector.java` (`PlaceNameNormalizer`, whole-word `bk`, compact `mcdonalds` / `dominos` / `bobs`)
- [x] T005 [P] Create `src/main/java/br/voy/domain/service/OwnBaseProvenance.java` (origin or `place_source_link` OSM/FSQ_OS/CADASTUR/CURATOR; request view only)
- [x] T006 Add request-only `ownBase` on `src/main/java/br/voy/domain/entity/Place.java` if the comparator needs a ranking flag that is not persisted

## Phase 3: US1 Visit and city filter (P1) MVP

**Goal**: Discover and nearby drop lodging, apartment/condo, bank, school, courthouse, department store, `locality`/city, and untyped rows, even without `placeType`. Restaurant+lodging stays.

**Independent Test**: `VisitPlacePolicyTest`, `LocalFirstRankingHttpPostgresTest`, `NearbyVisitFilterHttpPostgresTest`

- [x] T007 [P] [US1] Write `src/test/java/br/voy/domain/service/VisitPlacePolicyTest.java` including FSQ breadcrumbs such as `Dining and Drinking > Restaurant > Fried Chicken Joint`
- [x] T008 [US1] Apply `VisitPlacePolicy` in `DiscoverPlacesService`, `GoogleFallbackService`, and `GetNearbyPlacesService` before `normalizePlace`

## Phase 4: US2 Chain name detection (P1)

**Goal**: McDonald's / Méqui / Hard Rock / Domino's / Bob's count as chain without writing `is_chain`. `bk` does not match `Bank`.

**Independent Test**: `ChainPlaceDetectorTest`, `LocalFirstRankingHttpPostgresTest`

- [x] T009 [P] [US2] Write `src/test/java/br/voy/domain/service/ChainPlaceDetectorTest.java`
- [x] T010 [US2] Use `ChainPlaceDetector` in ranking and in `LocalPlaceSignals` without persisting `is_chain`

## Phase 5: US3 LocalScore provenance (P1)

**Goal**: Google-only rows get `hidden`/`value`/`hotspot` 0 even with category and hotspot. Own-base keeps hidden/value 1. Recompute clears old Google scores.

**Independent Test**: `LocalPlaceSignalsTest`, `LocalScoreRecomputeJobTest`, `LocalFirstRankingHttpPostgresTest`

- [x] T011 [US3] Edit `src/main/java/br/voy/domain/service/LocalPlaceSignals.java` for provenance, chain detector, and attraction observation with empty hotspots
- [x] T012 [US3] Edit `src/main/java/br/voy/infrastructure/job/LocalScoreRecomputeJob.java` to resolve links with `findByPlaceIds`
- [x] T013 [P] [US3] Write `LocalPlaceSignalsTest` and extend `LocalScoreRecomputeJobTest`

## Phase 6: US4 Discover live ranking (P1)

**Goal**: Discover orders `is_local` → own-base → Google-only → observation; chain after non-chain; live score/observation without waiting for the job. OSM farther beats Google closer even with both scores null. `isLocal` stays false for OSM.

**Independent Test**: `LocalRelevanceComparatorTest`, `DiscoverPlacesServiceTest`, `LocalFirstRankingHttpPostgresTest`

- [x] T014 [US4] Edit `src/main/java/br/voy/domain/service/LocalRelevanceComparator.java` for four groups and chain key
- [x] T015 [US4] Edit `src/main/java/br/voy/domain/service/DiscoverPlacesService.java` to filter, resolve provenance, rank live, and keep fallback last-resort after own-base
- [x] T016 [P] [US4] Update `LocalRelevanceComparatorTest` and `DiscoverPlacesServiceTest`
- [x] T017 [US4] Write `src/test/java/br/voy/application/controller/LocalFirstRankingHttpPostgresTest.java` on Flyway Postgres

## Phase 7: US5 Nearby V1 visit filter (P2)

**Goal**: Nearby keeps 5 km default, distance order, and token 400. Hotel and locality leave the list.

**Independent Test**: `NearbyVisitFilterHttpPostgresTest`, `NearbyV2V1HttpPostgresTest`

- [x] T018 [US5] Keep the distance comparator in `GetNearbyPlacesService`; only add `VisitPlacePolicy`
- [x] T019 [US5] Write `src/test/java/br/voy/application/controller/NearbyVisitFilterHttpPostgresTest.java` and keep an FSQ breadcrumb restaurant on the default nearby list

## Phase 8: US6 Fixtures, docs, verify (P2)

**Goal**: Existing discover/nearby ITs stay green after untyped rows drop. Docs record the ranking rule. `./mvnw clean verify` is green.

**Independent Test**: `DiscoverHttpPostgresTest`, `NearbyV2V1HttpPostgresTest`, `./mvnw clean verify`

- [x] T020 [US6] Give `NearbyV2HttpPostgresFixture.insertPlace` a visit `category`/`google_types`; patch other list fixtures that expect the row on discover/nearby
- [x] T021 [P] [US6] Write `docs/changes/2026-12-31-local-first-ranking.md`
- [x] T022 [US6] Run Coverage proofs and `./mvnw clean verify` with `IT_DATASOURCE_*`
- [x] T023 [US6] Mark `specs/80-local-first-ranking/checks.md` C1–C14 after the proofs pass

## Dependencies

- Phase 2 blocks US1–US5
- US4 depends on US1–US3
- US5 depends on US1
- US6 depends on US1–US5

## Parallel opportunities

- T003–T005 after T001
- T007 / T009 / T013 after their production types exist
- T021 anytime after behavior lands

## Implementation strategy

MVP is US1+US4 on discover. Nearby filter is US5. No PR in this session.
