# Tasks: Validar faixa de latitude e longitude em recomendações (Issue #85)

**Input**: `specs/85-latitude-validation/plan.md`, `specs/85-latitude-validation/checks.md`

**Prerequisites**: plan.md (required). Lean feature: no spec.md; user stories come from plan Flow, Surface, Landing and Criteria C1–C10. Decisions A–J are closed.

**Tests**: mandatory. Postgres + Flyway (`IT_DATASOURCE_*`). In-memory repositories and Mockito-only proofs do not close the issue ITs.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 range 400 on recommendations, US2 preserved 400/401 contracts, US3 in-range Gramado and (0,0), US4 OpenAPI/docs/isolation

## Phase 1: Setup

- [x] T001 [P] Add i18n keys `error.places.recommendation.latitude.out.of.range` and `error.places.recommendation.longitude.out.of.range` in `src/main/resources/messages.properties`
- [x] T002 Confirm no Flyway file: do not create `V47` and do not edit `src/main/resources/db/migration/V1`–`V46`

## Phase 2: Foundational

- [x] T003 Create `src/main/java/br/voy/domain/exception/InvalidRecommendationCoordinateException.java` carrying the i18n key (latitude or longitude; no Spring Web)
- [x] T004 [P] Create `src/main/java/br/voy/application/controller/RecommendedPlacesCoordinateValidator.java` as a plain class (no `@Component`): inclusive [-90, 90] / [-180, 180], reject null/NaN/Infinity, latitude first when both fail, accept `(0, 0)`
- [x] T005 [P] Create `src/main/java/br/voy/application/advice/InvalidRecommendationCoordinateAdvice.java` mapping the exception to 400 + `DefaultResponse` + i18n, following `InvalidPaginationTokenAdvice`
- [x] T006 Instantiate the validator in `src/main/java/br/voy/application/controller/PlaceController.java` (`new` in a final field) and call it in `getRecommendedPlaces` before `GetRecommendedPlacesUseCase`. Do not edit nearby, search, discover, details, registry, `ExceptionHandlerAdvice`, or `DiscoverPlacesWebSlice`

## Phase 3: US1 Range 400 (P1) MVP

**Goal**: Out-of-range latitude/longitude, NaN and infinities return 400 `DefaultResponse` with the range message, not 404. Inclusive bounds pass. Both axes failing reports latitude.

**Independent Test**: `RecommendedPlacesCoordinateValidatorTest`, `RecommendedPlacesCoordinateValidationIT` methods for C1–C4, `RecommendedPlacesCoordinateControllerTest#outOfRangeDoesNotCallUseCase`

- [x] T007 [P] [US1] Write `src/test/java/br/voy/application/controller/RecommendedPlacesCoordinateValidatorTest.java` for inclusive bounds, out-of-range values, NaN/Infinity/-Infinity, `(0, 0)` accepted, both-out-of-range reports latitude first
- [x] T008 [US1] Write `src/test/java/br/voy/application/controller/RecommendedPlacesCoordinateValidationIT.java` against `NearbyV2PostgresSupport` covering C1–C4 (`latitude=123`, `-90.0001`/`90.0001`, `longitude=181`/`-181`, both out of range, inclusive bounds, NaN/Infinity on both axes)
- [x] T009 [P] [US1] Write `src/test/java/br/voy/application/controller/RecommendedPlacesCoordinateControllerTest.java` with mocked `GetRecommendedPlacesUseCase`: range 400 does not call the use case

## Phase 4: US2 Preserved 400 format, missing param, API token (P1)

**Goal**: Non-numeric stays 400 `formato errado`. Missing latitude stays 400. Missing API token stays 401 even when latitude is 123. `ExceptionHandlerAdvice` stays untouched.

**Independent Test**: `RecommendedPlacesCoordinateValidationIT#nonNumericAndMissingKeepCurrentStatus`, `RecommendedPlacesCoordinateApiTokenIT#missingApiTokenReturns401BeforeRangeCheck`

- [x] T010 [US2] Cover C5 format and missing-parameter cases in `RecommendedPlacesCoordinateValidationIT`
- [x] T011 [US2] Write `src/test/java/br/voy/application/controller/RecommendedPlacesCoordinateApiTokenIT.java` with `voy.security.require-api-token=true` and Postgres Flyway: GET recommendations without `Authorization`, including `latitude=123`, returns 401

## Phase 5: US3 In-range Gramado and (0,0) (P1)

**Goal**: Gramado on Flyway-migrated Postgres (V21+V22) returns 200 with a non-empty list. `(0, 0)` is not a range 400 and stays 404 `não encontrado`.

**Independent Test**: `RecommendedPlacesCoordinateValidationIT#inRangeGramadoReturns200AndZeroZeroStays404`

- [x] T012 [US3] Cover C6 in `RecommendedPlacesCoordinateValidationIT` using `RecommendedPlacesTestData.GRAMADO_LATITUDE` / `GRAMADO_LONGITUDE` and `(0, 0)`

## Phase 6: US4 OpenAPI, docs, isolation (P2)

**Goal**: OpenAPI 400 keeps `DefaultResponse` and the existing smoke tokens, and adds the new range keys. Docs record the HTTP contract. Untouched files stay out of the diff.

**Independent Test**: `OpenApiDocsSmokeTest`; `git diff --name-only origin/develop...HEAD`; `./mvnw clean verify`

- [x] T013 [US4] Extend the 400 description of `getRecommendedPlaces` in `src/main/java/br/voy/application/controller/PlaceController.java` with the two new keys without removing `missing`, `error.places.recommendation.out.of.range`, or `error.places.recommendation.page.size.exceeded`
- [x] T014 [US4] Require those tokens and the new range keys in `src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java`
- [x] T015 [P] [US4] Write `docs/changes/2026-12-31-recommendation-coordinate-range.md`

## Phase 7: Polish

- [x] T016 Confirm no migration, no `GetRecommendedPlacesService`, no `ExceptionHandlerAdvice`, no `DiscoverPlacesWebSlice` / `PlaceControllerTest` / `DiscoverPlacesControllerTest` / `GetRecommendedPlacesServiceTest` edits, no secrets, no behavior comments/javadoc, Landing files ≤ 1000 lines
- [x] T017 Run the C1–C10 proofs and `./mvnw clean verify` with `IT_DATASOURCE_*`
- [x] T018 Mark `specs/85-latitude-validation/checks.md` C1–C10 from the proofs; save session notes. Do not open a PR. Do not run `/speckit.verify`.

## Dependencies

- Phase 1 before Phase 2
- Phase 2 before US1–US3
- US1 before US2 (same IT class)
- US3 after US1 IT class exists
- US4 after controller OpenAPI text exists
- Polish last

## Parallel opportunities

- T001 with T002
- T004 with T005 after T003
- T007 with T009 after T004/T006
- T015 with T014 after T013

## Implementation strategy

MVP is US1: range 400 on recommendations without touching the service. Then preserve current 400/401 contracts, lock Gramado 200 and `(0,0)` 404, then OpenAPI/docs.
