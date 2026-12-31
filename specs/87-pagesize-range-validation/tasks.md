# Tasks: Validar pageSize e range em GET /v1/places/recommendations (Issue #87)

**Input**: `specs/87-pagesize-range-validation/plan.md`, `specs/87-pagesize-range-validation/checks.md`

**Prerequisites**: plan.md (required). Lean feature: no spec.md; user stories come from plan Flow, Surface, Landing and Criteria C1–C10. Decisions D1–D8 are closed.

**Tests**: mandatory. Postgres + Flyway (`NearbyV2PostgresSupport.register` + `recreateAndMigrate` / `IT_DATASOURCE_*`). H2, `RecommendedPlacesIntegrationTest` and Mockito-only proofs do not close the issue.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 reject invalid pageSize/range, US2 keep valid defaults and current ceilings, US3 OpenAPI/docs/isolation

## Phase 1: Setup

- [x] T001 [P] Add i18n keys `error.places.recommendation.page.size.invalid` and `error.places.recommendation.range.invalid` in `src/main/resources/messages.properties`
- [x] T002 Confirm no Flyway migration; V1–V46 stay untouched

## Phase 2: Foundational

- [x] T003 Map `javax.validation.ConstraintViolationException` to HTTP 400 `DefaultResponse` in `src/main/java/br/voy/application/advice/ExceptionHandlerAdvice.java`
- [x] T004 Add class-level `@Validated` on `src/main/java/br/voy/application/controller/PlaceController.java` without changing latitude, longitude, or `nextPageToken`

## Phase 3: US1 Reject pageSize < 1 and negative range (P1) MVP

**Goal**: `pageSize=0`, `pageSize=-5` and `range=-1` return 400 with the resolved Portuguese `DefaultResponse.message`. The use case is not called. The default list is not returned.

**Independent Test**: `RecommendedPlacesQueryValidationHttpPostgresTest#pageSizeZeroReturns400`, `#pageSizeNegativeReturns400`, `#negativeRangeReturns400`

- [x] T005 [US1] Annotate `pageSize` with `@Min(value = 1, message = "{error.places.recommendation.page.size.invalid}")` and `range` with `@DecimalMin(value = "0", message = "{error.places.recommendation.range.invalid}")` in `src/main/java/br/voy/application/controller/PlaceController.java`
- [x] T006 [P] [US1] Create `src/test/java/br/voy/application/controller/RecommendedPlacesQueryValidationHttpPostgresTest.java` with `@SpringBootTest`, `@AutoConfigureMockMvc`, `@DynamicPropertySource` calling `NearbyV2PostgresSupport.register(registry)`, and `recreateAndMigrate()`
- [x] T007 [US1] Cover C1, C2 and C4 in `RecommendedPlacesQueryValidationHttpPostgresTest` (400, no `places`, Portuguese messages)

## Phase 4: US2 Keep omitted/valid values and current ceilings (P1)

**Goal**: Omitted `pageSize`/`range`, `pageSize=1` and `range=0` stay accepted. `pageSize=51` and `range=100` stay 400 with the existing ceiling messages.

**Independent Test**: `RecommendedPlacesQueryValidationHttpPostgresTest` methods named in C3

- [x] T008 [US2] Cover C3 in `RecommendedPlacesQueryValidationHttpPostgresTest` against the Flyway V21 Gramado seed

## Phase 5: US3 OpenAPI, docs, isolation (P2)

**Goal**: OpenAPI 400 cites the two new keys. Docs record the HTTP contract. Service, #85 lat/lon and #86 token stay out of the diff.

**Independent Test**: `OpenApiDocsSmokeTest`; `git diff --name-only origin/develop...HEAD`

- [x] T009 [US3] Extend the recommendations 400 description in `src/main/java/br/voy/application/controller/PlaceController.java` with `error.places.recommendation.page.size.invalid` and `error.places.recommendation.range.invalid`
- [x] T010 [P] [US3] Assert those two keys in `src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java`
- [x] T011 [P] [US3] Write `docs/changes/2026-12-31-recommendations-pagesize-range-validation.md`

## Phase 6: Polish

- [x] T012 Confirm `GetRecommendedPlacesService`, #85 lat/lon, #86 `nextPageToken`, no V1–V46 edits, no secrets, no behavior comments/javadoc, Landing files ≤ 1000 lines
- [x] T013 Run `./mvnw clean verify` with `IT_DATASOURCE_*` and keep Surefire/Failsafe green
- [x] T014 Mark `specs/87-pagesize-range-validation/checks.md` C1–C10 from the proofs; save session notes. Do not open a PR.

## Dependencies

- Phase 1 before Phase 2
- Phase 2 before US1
- US1 before US2 (same test class and controller annotations)
- US3 after US1 (OpenAPI describes the new 400 keys)
- Polish after US1–US3

## Parallel opportunities

- T001 and T002
- T006 with T003–T005 (test class vs production files)
- T010 and T011 after T009

## Implementation strategy

MVP is US1: invalid `pageSize`/`range` return 400. US2 locks the current valid and ceiling behavior. US3 documents OpenAPI and keeps sibling issues out of the diff.

## Notes

- `/speckit.tasks` setup script requires `spec.md`; this lean slug has only `plan.md` and `checks.md`, so tasks were derived from those files, matching `specs/73-login-rate-limit/tasks.md`.
- Tests land with the behavior. No Red-Green-Refactor loop.
