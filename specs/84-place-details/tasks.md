# Tasks: Detalhes de lugar local-first (Issue #84)

**Input**: `specs/84-place-details/plan.md`, `checks.md`

**Tests**: obrigatórios; Postgres + Flyway (`voy_nearby_v2_it`, `IT_DATASOURCE_*`). Provas HTTP em Surefire (`./mvnw test -Dtest=PlaceDetailsHttpPostgresTest`). Sem repositório em memória e sem prova só com Mockito.

**Note**: o fluxo Lean não gera `spec.md`. As user stories abaixo saem do Problem, Flow e Criteria do plano aceito.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

- [x] T001 Confirm no Flyway change: `src/main/resources/db/migration` stays at V46; do not add V47
- [x] T002 [P] Confirm reuse of `PlaceRepository`, `PlaceSourceLinkRepository`, `OwnBasePlaceMatcher`, `PlaceMissingException`, `GooglePlacesPort`

## Phase 2: Foundational

- [x] T003 Add additive `id` and `fromLocal(Place, List<PlacePhoto>)` on `src/main/java/br/voy/domain/entity/PlaceDetails.java` with empty `businessHours`
- [x] T004 Map additive `id` and treat null `businessHours` as empty list in `src/main/java/br/voy/application/controller/response/PlaceDetailsResponse.java`

## Phase 3: US1 Local-first details by googlePlaceId (P1) MVP

**Goal**: Published local rows open **200** from the database without calling Google.

**Independent Test**: `./mvnw test -Dtest=GetPlaceDetailsServiceTest,PlaceDetailsHttpPostgresTest`

- [x] T005 [US1] Implement local lookup by `google_place_id` and serve stored fields in `src/main/java/br/voy/domain/service/GetPlaceDetailsService.java`
- [x] T006 [US1] Cover googlePlaceId hit, seed V21/V22 ids, closed row and `(0,0)` in `src/test/java/br/voy/domain/service/GetPlaceDetailsServiceTest.java` and `src/test/java/br/voy/application/controller/PlaceDetailsHttpPostgresTest.java`

## Phase 4: US2 Internal numeric id (P1)

**Goal**: Digit-only path resolves only as internal id; missing numeric id is **404** without Google.

**Independent Test**: `./mvnw test -Dtest=GetPlaceDetailsServiceTest,PlaceControllerTest,PlaceDetailsHttpPostgresTest`

- [x] T007 [US2] Resolve digit-only path only with `findPlaceById` in `GetPlaceDetailsService.java`; missing numeric id throws `PlaceMissingException` without Google or `findPlaceByGooglePlaceId`
- [x] T008 [US2] Rewrite details **404** mapping in `src/test/java/br/voy/application/controller/PlaceControllerTest.java` without exceeding 1000 lines
- [x] T009 [US2] Prove published internal id **200** and missing internal id **404** in `PlaceDetailsHttpPostgresTest.java`

## Phase 5: US3 Source link, visibility and merge (P2)

**Goal**: Empty `google_place_id` still opens via `GOOGLE` link; unpublished or broken merge is **404** without Google.

**Independent Test**: `./mvnw test -Dtest=GetPlaceDetailsServiceTest,PlaceDetailsHttpPostgresTest`

- [x] T010 [US3] Fall back to `PlaceSourceLinkRepository.findBySourceAndExternalId(GOOGLE, placeId)` and `OwnBasePlaceMatcher.canonicalPublished` in `GetPlaceDetailsService.java`
- [x] T011 [US3] Cover source-link hit, `PENDING_REVIEW`, absorbed survivor and broken chain in `GetPlaceDetailsServiceTest.java` and `PlaceDetailsHttpPostgresTest.java`

## Phase 6: US4 Google fallback and missing mapping (P2)

**Goal**: Non-numeric local miss reads Google; not found / zero results / invalid request become **404**; fallback does not persist.

**Independent Test**: `./mvnw test -Dtest=GetPlaceDetailsServiceTest,PlaceControllerTest,PlaceDetailsHttpPostgresTest`

- [x] T012 [US4] Call `GooglePlacesPort.getPlaceDetails` only on non-numeric local miss; map not found / zero results / invalid request to `PlaceMissingException`; keep 429/403/500; do not persist
- [x] T013 [US4] Cover fallback success, 404 mapping, remaining Google errors and no insert in `GetPlaceDetailsServiceTest.java` and `PlaceDetailsHttpPostgresTest.java`

## Phase 7: US5 Photos, hours, OpenAPI (P3)

**Goal**: Local hit returns stored gallery or `[]`, empty hours, additive `id`; OpenAPI documents internal id or `googlePlaceId` and **404**.

**Independent Test**: `./mvnw test -Dtest=PlaceDetailsResponseTest,OpenApiDocsSmokeTest,PlaceDetailsHttpPostgresTest`

- [x] T014 [P] [US5] Load stored photos with `findAllPlacePhotoById`; empty gallery stays `[]` and does not download photos
- [x] T015 [P] [US5] Update OpenAPI on `src/main/java/br/voy/application/controller/PlaceController.java` and `src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java`
- [x] T016 [US5] Cover null `businessHours`, additive `id` and photo URL key stripping in `src/test/java/br/voy/application/controller/response/PlaceDetailsResponseTest.java`

## Phase 8: Polish

- [x] T017 Write `docs/changes/2026-12-31-place-details-local-first.md`
- [x] T018 Run C1–C14 proofs and `./mvnw clean verify` with `IT_DATASOURCE_*`
- [x] T019 Confirm no migration diff, Landing files ≤ 1000 lines, no explanatory comments or javadoc

## Dependencies

- Phase 2 before US1–US5
- US1 before US2–US4 (same service)
- US5 OpenAPI can proceed after T004
- Polish after all stories

## Implementation Strategy

MVP is US1 + US2: recommended `googlePlaceId` and internal id open from the local database. Then visibility, fallback, photos and OpenAPI.
