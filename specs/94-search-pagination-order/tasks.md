# Tasks: Paginação da busca com ordem global (Issue #94)

**Input**: `specs/94-search-pagination-order/plan.md`, `specs/94-search-pagination-order/checks.md`

**Prerequisites**: plan.md (required). Lean feature: no spec.md; user stories come from plan Flow, Surface, Landing and Criteria C1–C16. Decisions A–M are closed.

**Tests**: mandatory. Postgres + Flyway (`IT_DATASOURCE_*`). In-memory repositories and Mockito-only proofs do not close the issue ITs.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 global order snapshot, US2 Google skip/walk, US3 token 400, US4 OpenAPI/docs/gates

## Phase 1: Setup

- [x] T001 Add Flyway `src/main/resources/db/migration/V47__search_snapshot.sql` (`registration.search_snapshot`, PK `id`, `place_ids`, `expires_at timestamptz`, index on `expires_at`; no secrets; do not edit V1–V46)
- [x] T002 [P] Add `voy.places.search.snapshot-max` default 200 in `src/main/resources/application.yaml`

## Phase 2: Foundational

- [x] T003 Create `src/main/java/br/voy/domain/entity/SearchSnapshot.java` (ordered place ids + expiry)
- [x] T004 [P] Create `src/main/java/br/voy/domain/ports/SearchSnapshotPort.java` (`put` / `get` / `purgeExpired`)
- [x] T005 Create `src/main/java/br/voy/infrastructure/repository/relational/JdbcSearchSnapshotAdapter.java` (advisory lock distinct from discover, purge on `put`, evict oldest at cap, no `@Scheduled`)
- [x] T006 [P] Create `src/main/java/br/voy/domain/utils/SearchPaginationToken.java` (JSON+HMAC, bind place + lat/lng 4 decimals + types + ordination, offset, snapshotKey, expiresAt)
- [x] T007 [P] Add `textSearchWithoutPhotos` on `GooglePlacesPort`, `GooglePlacesAdapter`, and `GooglePlacesAdapterMock` so ranking collection does not download list photos

## Phase 3: US1 Global order across pages (P1) MVP

**Goal**: Page 2 continues the ranking collected on page 1; closest order never restarts to a smaller distance.

**Independent Test**: `SearchPlacesServiceTest#mustKeepClosestOrderAcrossPagesWhenGoogleLaterPageHasNearerHit`, `SearchPlacesPaginationIT#pageTwoDoesNotRestartCloserDistances`

- [x] T008 [US1] Rewrite `SearchPlacesService` to collect the first-page set, sort with decision G, freeze ids in the snapshot when ranking exceeds one page, and slice continuations from the snapshot without re-sorting a new Google batch
- [x] T009 [US1] Reload continuation places with `findPlacesByIds` and restore snapshot order; recompute `distanceFromUserLocation`
- [x] T010 [P] [US1] Extend `SearchPlacesServiceTest` for C1–C3 slice/order proofs
- [x] T011 [US1] Write `SearchPlacesPaginationIT` against Flyway-migrated Postgres for C1/C5/C9

## Phase 4: US2 Skip Google on a full local page and walk at most 3 Text Search pages (P1)

**Goal**: Full local page skips Google (#92). Short local page walks Text Search until exhausted or 3 pages, first retry immediate then 2s+2s, ranking without per-hit photos.

**Independent Test**: `SearchPlacesServiceTest#mustSkipGoogleWhenDbFillsPage`, `#mustWalkGoogleTextSearchPagesUntilExhaustedOrCap`, `SearchPlacesPaginationIT#fullLocalPageDoesNotCallGoogle`

- [x] T012 [US2] Skip Text Search when eligible local hits `>= nearbyPageSize`; otherwise collect up to 3 Google pages with nearby-style token retry
- [x] T013 [US2] Persist Google hits with `saveIfAbsent`, drop hits that still have no `place.id`, keep 5 km and `types` filters
- [x] T014 [P] [US2] Update `SearchPlacesServiceTest` and `SearchPlacesRadiusIntegrationTest` for skip/walk/retry and `textSearchWithoutPhotos`
- [x] T015 [US2] Cover C4/C6 in `SearchPlacesPaginationIT`

## Phase 5: US3 Invalid continuation token returns 400 (P1)

**Goal**: Present invalid/tampered/expired/mismatched/missing-snapshot tokens return 400 `error.places.pagination.token.invalid`; blank token is first page (#86). Do not change recommendations.

**Independent Test**: `SearchPlacesServiceTest#mustTreatInvalidTokenAsInvalidPaginationToken`, `SearchPlacesPaginationIT#invalidTokenReturns400WithoutGoogle`

- [x] T016 [US3] Decode search tokens with `SearchPaginationToken`; throw `InvalidPaginationTokenException` on failure; `isBlank()` stays first page
- [x] T017 [P] [US3] Replace `mustTreatInvalidTokenAsFirstPage` and add blank-token, binding-mismatch, and continuation-without-Google unit tests
- [x] T018 [US3] Cover C8–C10 in `SearchPlacesPaginationIT` (400, no Google call)

## Phase 6: US4 OpenAPI, docs, snapshot cap (P2)

**Goal**: OpenAPI 400 cites the i18n key; snapshot TTL/cap/purge; docs of the behavior change.

**Independent Test**: `OpenApiDocsSmokeTest`, `SearchPlacesPaginationIT#snapshotExpiresAndCapEvictsOldest`

- [x] T019 [US4] Update search 400 OpenAPI in `PlaceController.java` to cite `error.places.pagination.token.invalid`
- [x] T020 [P] [US4] Assert that key in `OpenApiDocsSmokeTest`
- [x] T021 [US4] Cover snapshot expiry and cap eviction in `SearchPlacesPaginationIT`
- [x] T022 [P] [US4] Write `docs/changes/2026-12-31-search-pagination-order.md`

## Phase 7: Polish

- [x] T023 Run Coverage proofs C1–C16, `./mvnw clean verify` with `IT_DATASOURCE_*`, and Places live IT when `PLACES_API_KEY` is present
- [x] T024 Confirm V1–V46 untouched, `GetRecommendedPlacesService` unchanged, no file over 1000 lines, no explanatory comments/javadoc

## Dependencies

- Phase 2 depends on Phase 1 (adapter needs V47)
- US1 depends on Phase 2
- US2 and US3 depend on US1 service rewrite
- US4 depends on US1–US3
- Polish depends on all stories

## Parallel opportunities

- T002 with T001 after migration name is fixed
- T004, T006, T007 after T003
- T010 with T011 after T008–T009
- T014 with T015 after T012–T013
- T017 with T018 after T016
- T020 and T022 with T019/T021

## Implementation strategy

MVP is US1+US2+US3 together: order, Google skip/walk, and 400 tokens share `SearchPlacesService`. US4 closes OpenAPI, snapshot cap, and docs. Do not implement #92 category union or #86 recommendations 400.
