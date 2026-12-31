# Tasks: Token de paginação inválido em recomendações e busca (Issue #86)

**Input**: `specs/86-invalid-page-token/plan.md`, `specs/86-invalid-page-token/checks.md`

**Prerequisites**: plan.md (required). Lean feature: no spec.md; user stories come from plan Flow, Surface, Landing and Criteria C1–C14. Decisions A–F are closed.

**Tests**: mandatory. Postgres + Flyway (`IT_DATASOURCE_*`). In-memory repositories and Mockito-only proofs do not close the issue ITs.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 recommendations 400, US2 search 400, US3 blank/valid pagination, US4 nearby/discover/OpenAPI/docs

## Phase 1: Setup

- [x] T001 Confirm no Flyway change: V1–V46 stay untouched and this issue adds no `V47` under `src/main/resources/db/migration/`
- [x] T002 [P] Confirm reuse of `InvalidPaginationTokenException`, `InvalidPaginationTokenAdvice` and `error.places.pagination.token.invalid` (no new exception, advice or i18n key)

## Phase 2: Foundational

- [x] T003 Change `decodeOffset` in `src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java`: `isBlank()` → offset 0; encoder `IllegalArgumentException` → `InvalidPaginationTokenException`
- [x] T004 Change `decodePagination` in `src/main/java/br/voy/domain/service/SearchPlacesService.java`: `isBlank()` → initial state; encoder failure → `InvalidPaginationTokenException`; drop the first-page fallback log
- [x] T005 [P] Append `error.places.pagination.token.invalid` to the OpenAPI 400 descriptions of recommendations and search in `src/main/java/br/voy/application/controller/PlaceController.java`, keeping `missing`, `error.places.recommendation.out.of.range` and `error.places.recommendation.page.size.exceeded` on recommendations

## Phase 3: US1 Recommendations reject invalid tokens (P1) MVP

**Goal**: `GET /v1/places/recommendations` with a present invalid `nextPageToken` returns 400 and the nearby i18n message, without querying `PlaceRepository`.

**Independent Test**: `InvalidPageTokenHttpPostgresIT#recommendationsInvalidTokenReturns400`, `GetRecommendedPlacesInvalidPageTokenTest`

- [x] T006 [P] [US1] Create `src/test/java/br/voy/domain/service/GetRecommendedPlacesInvalidPageTokenTest.java` for malformed, unsigned Base64, tampered HMAC, blank tokens, and no repository call
- [x] T007 [US1] Replace the first-page expectation in `testGetRecommendedPlacesWithPaginationShouldHandleInvalidToken` in `src/test/java/br/voy/domain/service/GetRecommendedPlacesServiceTest.java` with `assertThrows`, without adding methods
- [x] T008 [US1] Cover recommendations 400 in `src/test/java/br/voy/application/advice/InvalidPaginationTokenAdviceTest.java`

## Phase 4: US2 Search rejects invalid tokens (P1)

**Goal**: `POST /v1/places/search` with a present invalid query `nextPageToken` returns the same 400, without calling `PlaceRepository` or `GooglePlacesPort.textSearch`.

**Independent Test**: `InvalidPageTokenHttpPostgresIT#searchInvalidTokenReturns400`, `SearchPlacesServiceTest#mustRejectInvalidPaginationToken`

- [x] T009 [US2] Replace `mustTreatInvalidTokenAsFirstPage` with `mustRejectInvalidPaginationToken` in `src/test/java/br/voy/domain/service/SearchPlacesServiceTest.java` covering the three invalid forms and zero repository/Google calls; keep blank tokens on the first page
- [x] T010 [US2] Cover search 400 in `src/test/java/br/voy/application/advice/InvalidPaginationTokenAdviceTest.java`

## Phase 5: US3 Blank tokens and valid HMAC pagination (P1)

**Goal**: Omitted, empty and `" "` tokens stay on the first page. A valid HMAC token from page 1 still returns page 2 on both routes.

**Independent Test**: `InvalidPageTokenHttpPostgresIT#blankOrMissingTokenKeepsFirstPage`, `#validHmacTokenReturnsSecondPage`

- [x] T011 [US3] Create `src/test/java/br/voy/application/controller/InvalidPageTokenHttpPostgresIT.java` with `PostgresItSupport`, Flyway, mocked `GooglePlacesPort`, Gramado recommendation seed, and at least 21 matching search places within 5 km
- [x] T012 [US3] Cover C1–C6 in `InvalidPageTokenHttpPostgresIT` (`recommendationsInvalidTokenReturns400`, `searchInvalidTokenReturns400`, `malformedUnsignedAndTamperedTokensReturn400`, `blankOrMissingTokenKeepsFirstPage`, `validHmacTokenReturnsSecondPage`)

## Phase 6: US4 Nearby, discover, OpenAPI, docs (P2)

**Goal**: Nearby stays 400, discover stays 422, OpenAPI documents the new 400 text, HTTP contract is recorded.

**Independent Test**: `InvalidPageTokenHttpPostgresIT#nearbyStays400AndDiscoverStays422`, `OpenApiDocsSmokeTest`

- [x] T013 [US4] Cover C7 in `InvalidPageTokenHttpPostgresIT#nearbyStays400AndDiscoverStays422`
- [x] T014 [P] [US4] Require `error.places.pagination.token.invalid` on recommendations and search 400 in `src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java`, keeping the three existing recommendations 400 fragments
- [x] T015 [P] [US4] Write `docs/changes/2026-12-31-invalid-page-token.md`

## Phase 7: Polish

- [x] T016 Confirm production diff is limited to `decodeOffset`, `decodePagination` and OpenAPI 400 text; no comments/javadoc; Landing files ≤ 1000 lines except the existing `GetRecommendedPlacesServiceTest` body swap
- [x] T017 Run `./mvnw clean verify` with `IT_DATASOURCE_*` and `RUN_PLACES_LIVE_IT=true ./scripts/run-places-live-it.sh`
- [x] T018 Mark `specs/86-invalid-page-token/checks.md` C1–C14 from the proofs; save session notes. Do not open a PR. Do not run `/speckit.verify`.

## Dependencies

- Phase 1 before Phase 2
- Phase 2 before US1–US4
- US1 and US2 can proceed after Phase 2
- US3 depends on US1 and US2 decode behavior
- US4 depends on US3 IT class existing
- Polish depends on US1–US4

## Parallel opportunities

- T002 with T001
- T005 with T003/T004 after the decode methods exist
- T006 with T009 (different test files)
- T014 with T015

## Implementation strategy

MVP is US1: recommendations reject invalid tokens with 400. Then US2 search, US3 blank/valid pagination on Postgres, US4 contract leftovers, then Gate 1 and Gate 2.
