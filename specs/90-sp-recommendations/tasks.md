# Tasks: Recomendações vazias em São Paulo (Issue #90)

**Input**: `specs/90-sp-recommendations/plan.md`, `specs/90-sp-recommendations/checks.md`

**Prerequisites**: plan.md (required). Lean plan; no spec.md.

**Tests**: Required. Postgres + Flyway (`IT_DATASOURCE_*`). Mockito-only does not close C1–C5 or C9.

**Organization**: User stories from the plan Criteria.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

- [X] T001 Confirm branch `fix/90-sp-recommendations` and read `specs/90-sp-recommendations/plan.md` and `checks.md`
- [X] T002 [P] Confirm no Flyway change: V1–V46 stay untouched; no V47

## Phase 2: Foundational (blocking)

- [X] T003 Add `List<Place> findActiveRecommendedPlacesWithinBoundingBox(BoundingBox, LocalDate)` with default `List.of()` in `src/main/java/br/voy/domain/repository/PlaceRepository.java` (do not delegate to `findPlacesWithinBoundingBox`)
- [X] T004 [P] Add active-recommendation bounding-box query in `src/main/java/br/voy/infrastructure/repository/jpa/PlaceJpaRepository.java`
- [X] T005 Implement the new port with `toListWithoutPhotos` in `src/main/java/br/voy/infrastructure/repository/relational/RelationalPlaceRepository.java`
- [X] T006 [P] Implement the new port in `src/test/java/br/voy/testsupport/MapPlaceRepository.java`
- [X] T006b [P] Add `src/test/java/br/voy/testsupport/RecommendedPlacesServiceFixture.java` as shared Mockito setup for `GetRecommendedPlacesEmptyPathTest` and `SponsoredOnlyRecommendationTest`, so those tests do not duplicate field injection or grow `GetRecommendedPlacesServiceTest`

## Phase 3: User Story 1 - Empty path 404 without the 10→50 loop (P1) MVP

**Goal**: São Paulo with no active sponsor returns 404 `não encontrado` after one ceiling read and no organic photo load.

**Independent Test**: `RecommendedPlacesEmptyPathHttpPostgresTest#saoPauloWithoutSponsorsReturns404` and `GetRecommendedPlacesEmptyPathTest`

### Tests

- [X] T007 [P] [US1] Add `src/test/java/br/voy/domain/service/GetRecommendedPlacesEmptyPathTest.java` for one ceiling read, Java filters, and seed-on `finish`
- [X] T008 [P] [US1] Add `src/test/java/br/voy/application/controller/RecommendedPlacesEmptyPathHttpPostgresTest.java` for SP 404, organic SP 404, Gramado 200

### Implementation

- [X] T009 [US1] Probe the expansion ceiling in `src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java`; skip 10→50 when the probe is empty; seed off → 404; seed on → `finish`
- [X] T010 [US1] Keep `decodeOffset` and current lat/lng, `pageSize`, `range` validation unchanged

## Phase 4: User Story 2 - Gramado list and page photos (P1)

**Goal**: Gramado still returns 200; photos load only for the returned page via `findPlacesByIds`.

**Independent Test**: `RecommendedPlacesEmptyPathHttpPostgresTest#gramadoSeedStillReturns200SortedByRankingThenDistance` and `#gramadoPageStillHydratesPrincipalPhoto`

- [X] T011 [US2] Hydrate principal photos for the returned page only in `GetRecommendedPlacesService.java` using `findPlacesByIds`
- [X] T012 [US2] Cover Gramado 200, ranking/distance order, and page photo in `RecommendedPlacesEmptyPathHttpPostgresTest.java`

## Phase 5: User Story 3 - Candidate port without place_photos (P1)

**Goal**: The new port returns active sponsors only and does not read `place_photos`.

**Independent Test**: `RecommendedPlacesCandidatePostgresTest`

- [X] T013 [US3] Add `src/test/java/br/voy/infrastructure/repository/relational/RecommendedPlacesCandidatePostgresTest.java` on Flyway Postgres

## Phase 6: User Story 4 - Expansion and seed stay intact (P2)

**Goal**: Incomplete sponsored pages still expand; seed policy unchanged; existing unit tests keep working after stub retarget.

**Independent Test**: `GetRecommendedPlacesServiceTest#shouldExpandBoundingBoxWhenInitialRadiusHasInsufficientPlaces`, `SponsoredOnlyRecommendationTest`, `NearbyV2SeedHttpPostgresTest`

- [X] T014 [US4] Keep the expansion loop for incomplete sponsored pages in `GetRecommendedPlacesService.java` without capping to `range`
- [X] T015 [P] [US4] Retarget stubs/verifies in `src/test/java/br/voy/domain/service/GetRecommendedPlacesServiceTest.java` without growing the file
- [X] T016 [P] [US4] Retarget stubs in `SponsoredOnlyRecommendationTest.java`, `GetRecommendedPlacesDefaultWindowTest.java`, and `HardExclusionListsTest.java`

## Phase 7: Polish

- [X] T017 Write `docs/changes/2026-12-31-recommendations-empty-path.md`
- [X] T018 Run check proofs and `./mvnw clean verify` with `IT_DATASOURCE_*`
- [X] T019 Confirm `GetRecommendedPlacesServiceTest.java` line count ≤ 1206 and other Landing Java files ≤ 1000

## Dependencies

- Phase 2 before US1–US4
- US1 before US2 photo hydration on the HTTP path
- US3 can follow T003–T005
- US4 depends on T009 and T015–T016

## Parallel opportunities

- T004 / T006 after T003
- T007 / T008 after Phase 2
- T015 / T016 after T009

## Implementation strategy

MVP is US1 (fast 404). Then Gramado 200 + photos, candidate IT, expansion/seed retarget, verify.
