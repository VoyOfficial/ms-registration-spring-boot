# Tasks: Raio das recomendações respeita o `range` pedido

**Input**: `specs/93-recommendations-radius/plan.md`, `checks.md`

**Tests**: obrigatórios; Postgres + Flyway (`NearbyV2PostgresSupport.register` + `recreateAndMigrate`, `IT_DATASOURCE_*`). Sem H2 e sem Mockito como única prova de C1–C4, C7 e C11.

**Note**: fluxo Lean; não há `spec.md`. Histórias derivadas do Criteria 1–14.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

- [x] T001 Confirm branch `fix/93-recommendations-radius` at plan HEAD and read `specs/93-recommendations-radius/plan.md` and `checks.md`
- [x] T002 Confirm no Flyway file under `src/main/resources/db/migration/` will be added or edited
- [x] T003 [P] Confirm `IT_DATASOURCE_URL`, `IT_DATASOURCE_NO_ADMIN_URL`, `IT_DATASOURCE_USERNAME`, `IT_DATASOURCE_PASSWORD` for Postgres

## Phase 2: Foundational

- [x] T004 Keep `PlaceRepository.findPlacesWithinBoundingBox` as the candidate read on current `develop` (`src/main/java/br/voy/domain/repository/PlaceRepository.java`)
- [x] T005 Keep `LIMIT_MAX_BOUNDING_BOX` only as the `range` ceiling in `src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java`

## Phase 3: US1 Hard recommendation radius (P1)

**Goal**: `range` or the 10 km default is a hard haversine cap; no expansion; empty first page stays 404.

**Independent Test**: `RecommendedPlacesRadiusHttpPostgresTest` on Flyway seeds with `limitMaxBoundingBox=100`

- [x] T006 [P] [US1] Create `src/test/java/br/voy/domain/service/GetRecommendedPlacesRadiusTest.java` for haversine drop, bounding-box corner, single candidate read, default 10 km, and range above the ceiling
- [x] T007 [P] [US1] Create `src/test/java/br/voy/application/controller/RecommendedPlacesRadiusHttpPostgresTest.java` with NearbyV2PostgresSupport, V21 seeds, Porto Alegre `range=50` and default range, Gramado default and `range=10`, page past end
- [x] T008 [US1] Query once at the effective radius and drop the expansion loop in `src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java`
- [x] T009 [US1] Remove unused `INCREMENTAL_BOUNDING_BOX_RADIUS_KM` from `GetRecommendedPlacesService` and from reflection setups in `GetRecommendedPlacesServiceTest`, `GetRecommendedPlacesDefaultWindowTest`, `HardExclusionListsTest`, `SponsoredOnlyRecommendationTest`; share `RecommendedPlacesServiceFixture` and `RecommendedPlaceFixtures` (setup compartilhado pelos testes de recomendação, exigido pelo gate de duplicação)
- [x] T010 [US1] Rewrite the two expansion cases in `src/test/java/br/voy/domain/service/GetRecommendedPlacesServiceTest.java` to assert a single read; add no new `@Test`; do not grow the file

## Phase 4: US2 Keep sibling and existing contracts (P2)

**Goal**: 400 above the ceiling, seed/exclusions unchanged, #85/#86/#87 HTTP contract unchanged, no #87/#90 code.

**Independent Test**: existing recommendation tests plus C13 IT method

- [x] T011 [US2] Keep `range` above `limitMaxBoundingBox` as 400; leave yaml default 50 and Render 100
- [x] T012 [US2] Add `siblingContractsUnchangedLatitude123InvalidTokenPageSizeZeroAndNegativeRange` to `RecommendedPlacesRadiusHttpPostgresTest`
- [x] T013 [US2] Do not add `@Min`/`@DecimalMin` or a #90 photo-less port in `PlaceController` / `GetRecommendedPlacesService`

## Phase 5: US3 OpenAPI hard cap text (P3)

**Goal**: `range` OpenAPI text says maximum radius and that farther places are omitted.

**Independent Test**: `OpenApiDocsSmokeTest`

- [x] T014 [US3] Update `range` `@Parameter` description in `src/main/java/br/voy/application/controller/PlaceController.java`
- [x] T015 [US3] Assert the new `range` text in `src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java`

## Phase 6: Polish

- [x] T016 [P] Write `docs/changes/2026-12-31-recommendations-radius.md`
- [x] T017 [P] Update `docs/obsidian/Modules/place.md` so recommendations no longer expand an empty bbox
- [x] T018 Mark `specs/93-recommendations-radius/checks.md` C1–C14 after proofs
- [x] T019 Run `./mvnw clean verify` with `IT_DATASOURCE_*`

## Dependencies

- Phase 2 after Phase 1
- US1 after Phase 2
- US2 after US1
- US3 after US1 (controller text independent of service, but smoke asserts the implemented description)
- Polish after US1–US3

## Parallel opportunities

- T003 with T001/T002
- T006 with T007
- T016 with T017

## Implementation strategy

Hard radius in the service first, then Postgres ITs with production ceiling 100, then OpenAPI, then `./mvnw clean verify`.
