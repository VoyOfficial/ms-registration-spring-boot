# Tasks: Busca local-first e reuso de foto (Issue #92)

**Input**: `specs/92-search-photo-refetch/plan.md`, `specs/92-search-photo-refetch/checks.md`

**Prerequisites**: plan.md (required). Lean plan; no spec.md.

**Tests**: Required by the plan and checks. Postgres Flyway ITs close C1, C2, C4, C5.

**Organization**: One story for the search path. Pagination (#94) and invalid token (#86) stay untouched.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 for the search photo-refetch story

## Phase 1: Setup

- [X] T001 Confirm branch `fix/92-search-photo-refetch` and read `specs/92-search-photo-refetch/plan.md` and `checks.md`
- [X] T002 [P] Add `voy.places.search.photo-budget-ms` default 5000 in `src/main/resources/application.yaml`

## Phase 2: Foundational

- [X] T003 Add default `textSearchWithoutPhotos` on `src/main/java/br/voy/domain/ports/GooglePlacesPort.java`
- [X] T004 [P] Map query terms to Google types in `src/main/java/br/voy/domain/service/PlaceSearchFilterMapper.java` (`restaurante`→`restaurant`, `bar`→`bar`, `museu`→`museum`; body labels unchanged)
- [X] T005 [P] Implement `textSearchWithoutPhotos` in `src/main/java/br/voy/infrastructure/agents/adapters/GooglePlacesAdapter.java` with `textSearchQuery` and `mapResultsWithoutPhotos`
- [X] T006 [P] Implement `textSearchWithoutPhotos` in `src/main/java/br/voy/infrastructure/agents/mocks/GooglePlacesAdapterMock.java` without photo download

## Phase 3: User Story 1 - Local-first search and page photo reuse (Priority: P1) 🎯 MVP

**Goal**: A full local page for `restaurante` skips Google and photo download. Incomplete pages use Text Search without photos, hydrate stored rows, and fetch list photos only for the current page.

**Independent Test**: `./mvnw test -Dtest=SearchPhotoRefetchHttpPostgresTest,SearchPlacesServiceTest`

### Tests for User Story 1

- [X] T007 [P] [US1] Cover skip, union dedup, hydration, page-only fetch, off-page skip, budget timeout, and `Pizza`+`Restaurantes` in `src/test/java/br/voy/domain/service/SearchPlacesServiceTest.java`; move stubs from `textSearch` to `textSearchWithoutPhotos`
- [X] T008 [P] [US1] Cover category tokens and free terms in `src/test/java/br/voy/domain/service/PlaceSearchFilterMapperTest.java`
- [X] T009 [P] [US1] Assert `textSearchWithoutPhotos` calls `textSearchQuery` and not `getPlacePhotos` in `src/test/java/br/voy/infrastructure/agents/adapters/GooglePlacesAdapterTest.java`
- [X] T010 [P] [US1] Assert mock Text Search without photos in `src/test/java/br/voy/infrastructure/agents/mocks/GooglePlacesAdapterMockTest.java`
- [X] T011 [US1] Add HTTP Postgres proofs in `src/test/java/br/voy/application/controller/SearchPhotoRefetchHttpPostgresTest.java` for C1, C2, C4, C5, C6, V42 skip
- [X] T012 [P] [US1] Point `src/test/java/br/voy/application/controller/SearchPlacesRadiusIntegrationTest.java` stubs at `textSearchWithoutPhotos`

### Implementation for User Story 1

- [X] T013 [US1] Union name hits with nearby category hits, dedup by `googlePlaceId`, skip Google on a full local page, call `textSearchWithoutPhotos`, reload with `findPlacesByGooglePlaceIds`, attach page photos within budget, skip stored `photo_reference` in `src/main/java/br/voy/domain/service/SearchPlacesService.java`
- [X] T014 [US1] Keep `decodePagination` invalid-token behavior and page-2 token encoding unchanged in `SearchPlacesService.java`

## Phase 4: Polish

- [X] T015 [P] Write `docs/changes/2026-12-31-search-photo-refetch.md`
- [X] T016 Run `./mvnw clean verify` with `IT_DATASOURCE_*` and mark `specs/92-search-photo-refetch/checks.md` C1–C12
- [X] T017 Confirm `git diff develop...HEAD` leaves discover, recommendations, fallback, nearby V1, and migrations untouched

## Dependencies

- Phase 2 before US1
- T013 depends on T003–T006
- T011 depends on T013
- T016 depends on T007–T015

## Parallel opportunities

- T004, T005, T006 after T003
- T007–T010 and T012 after T013 signatures exist; T011 after T013

## Implementation strategy

MVP is US1: local category union, skip Google, page photo budget, Postgres HTTP proof. No migration. No PR.
