# Tasks: Salvar lugar do Google com nome acima de 50 caracteres (Issue #91)

**Input**: `specs/91-place-name-length/plan.md`, `specs/91-place-name-length/checks.md`

**Prerequisites**: plan.md (required). Lean feature: no spec.md; user stories come from plan Flow, Surface, Landing and Criteria C1–C13. Decisions A–G are closed.

**Tests**: mandatory. Postgres + Flyway (`IT_DATASOURCE_*`). In-memory repositories and Mockito-only proofs do not close the issue ITs. `*IT` runs in Failsafe; `*Test` / `*PostgresTest` / `*ControllerTest` run in Surefire.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 persist Google name/address, US2 registry city/contact and google_types, US3 OSM historical match and curator cap, US4 schema safety and docs

## Phase 1: Setup

- [x] T001 Add Flyway `src/main/resources/db/migration/V47__widen_place_google_text.sql` (`name`/`address`/`city`/`contact` to `varchar(255)`, `google_types` to `TEXT`; no secrets; do not edit V1–V46)
- [x] T002 [P] Align `src/main/java/br/voy/infrastructure/model/PlaceModel.java` `googleTypes` with `@Column(name = "google_types", columnDefinition = "TEXT")`

## Phase 2: Foundational

- [x] T003 Raise `src/main/java/br/voy/domain/service/PlaceRowDefaults.java` `NAME_LIMIT` and `ADDRESS_LIMIT` to 255; add city/contact clip at 255; no `google_types` varchar clip
- [x] T004 Apply the new `PlaceRowDefaults` caps in `src/main/java/br/voy/domain/service/PlacePersistService.java` `saveIfAbsent` and `upsertPreservingOrigin` (name, address, city, contact)
- [x] T005 [P] Apply city/contact/name/address caps in `src/main/java/br/voy/domain/service/PlaceRegistryService.java` through `PlaceRowDefaults`

## Phase 3: US1 Persist Google name and address (P1) MVP

**Goal**: Search, nearby `saveIfAbsent`, and fallback store the full Google name and address up to 255. Search `POST /v1/places/search?place=&latitude=&longitude=` returns 200 with the full QA name.

**Independent Test**: `PlaceGoogleTextLengthIT#nameColumnAcceptsQaGoogleName`, `#searchPersistsFullGoogleName`, `#nearbySaveIfAbsentPersistsFullGoogleName`, `#addressLongerThan100Persists`, `#nameLongerThan255IsClipped`; `PlacePersistServiceTest`; `NearbyV2Round16HttpPostgresTest`

- [x] T006 [US1] Write `src/test/java/br/voy/application/controller/PlaceGoogleTextLengthIT.java` covering C1–C4, C6, C9, C10 and C13 against Flyway-migrated Postgres (`ddl-auto=none`)
- [x] T007 [P] [US1] Extend `src/test/java/br/voy/domain/service/PlacePersistServiceTest.java` so `saveIfAbsent` keeps the QA name and clips only above 255
- [x] T008 [US1] Update `src/test/java/br/voy/application/controller/NearbyV2Round16HttpPostgresTest.java` so fallback stores the full name and address instead of `substring(0, 50)` / `substring(0, 100)`

## Phase 4: US2 Registry city/contact and google_types TEXT (P1)

**Goal**: Registry persists city of 32 characters and phone longer than 20. `google_types` is `TEXT` and stores a join longer than 500.

**Independent Test**: `PlaceGoogleTextLengthIT#registryPersistsLongCityAndContact`, `#googleTypesPersistAsText`

- [x] T009 [US2] Cover C5 and C6 in `PlaceGoogleTextLengthIT` (Postgres IT, not H2 `PlaceRegistryIntegrationTest`)

## Phase 5: US3 OSM historical match and curator cap (P2)

**Goal**: Discover fallback still reuses an OSM row whose stored name is exactly the historical raw `substring(0, 50)` of the Google name, then stores the full name. `POST /v1/curators/places` with 51 characters stays 422.

**Independent Test**: `DiscoverHttpPostgresTest#fallbackMatchesClippedLongName`, `#closedFallbackClosesClippedLongOsmName`; `CuratorPlaceControllerTest#curatorNameLongerThan50Still422`

- [x] T010 [US3] Match historical 50-character OSM names in `src/main/java/br/voy/domain/service/OwnBasePlaceMatcher.java` only when the stored name length is exactly 50
- [x] T011 [US3] Update `DiscoverHttpPostgresTest` existing clip tests so the OSM row keeps matching and can store the full name; do not add long methods (file stays ≤ 1000 lines)
- [x] T012 [P] [US3] Add `CuratorPlaceControllerTest#curatorNameLongerThan50Still422` for `POST /v1/curators/places`

## Phase 6: US4 Schema safety, Flyway latest, docs (P2)

**Goal**: After V47 there is no view in `registration`; PK, uniques and `idx_place_visibility_lat_lon` remain; `ALTER TYPE` does not rewrite `place`. Existing login IT accepts Flyway 47 as latest.

**Independent Test**: `PlaceGoogleTextLengthIT#widenedColumnsKeepIndexesAndHaveNoViews`; `./mvnw clean verify`

- [x] T013 [US4] Cover C13 in `PlaceGoogleTextLengthIT`
- [x] T014 [US4] Accept Flyway version 47 as latest in `src/test/java/br/voy/application/controller/AuthAcceptance.java`
- [x] T015 [P] [US4] Write `docs/changes/2026-12-31-place-name-length.md`

## Phase 7: Polish

- [x] T016 Confirm no V1–V46 edits, `about` untouched, curator `@Size(max = 50)` unchanged, no secrets, no behavior comments/javadoc, Landing files ≤ 1000 lines
- [x] T017 Run `./mvnw clean verify` with `IT_DATASOURCE_*` and keep Surefire/Failsafe green
- [x] T018 Mark `specs/91-place-name-length/checks.md` C1–C13 from the proofs; save session notes. Do not open a PR. Do not run `/speckit.verify`.

## Dependencies

- Phase 1 before Phase 2
- Phase 2 before user stories
- US1 is the MVP
- US2 depends on V47 and persist caps
- US3 depends on raised `PlaceRowDefaults` so fallback no longer clips to 50 before match
- US4 depends on V47
- Polish depends on all stories

## Parallel opportunities

- T002 with T001
- T005 with T004 after T003
- T007 with T006 after persist caps
- T012 with T010/T011
- T015 with T013/T014

## Implementation strategy

MVP is US1: V47 + persist full Google name on search/nearby. Then registry/types, OSM match, curator cap, schema safety, `./mvnw clean verify`.
