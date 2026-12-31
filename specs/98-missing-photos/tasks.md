# Tasks: Lugares sem foto nas recomendações e no discover

**Input**: `specs/98-missing-photos/plan.md`, `checks.md`

**Tests**: obrigatórios; Postgres + Flyway (`voy_nearby_v2_it`). Sem repositório em memória e sem prova só com Mockito para os ITs pedidos. Google externo stubado.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

- [x] T001 Add Flyway `src/main/resources/db/migration/V47__place_photo_checked_at.sql` (`photo_checked_at` on `registration.place`; do not edit V1–V46)
- [x] T002 [P] Map `photoCheckedAt` on `src/main/java/br/voy/domain/entity/Place.java` and `src/main/java/br/voy/infrastructure/model/PlaceModel.java`
- [x] T003 [P] Add `principalPhotoReference` on `src/main/java/br/voy/domain/entity/PlaceDetails.java` without gallery bytes

## Phase 2: Foundational

- [x] T004 Copy the first Details `photo_reference` in `src/main/java/br/voy/infrastructure/agents/adapters/GooglePlacesAdapter.java` `getPlaceDetailsWithoutPhotos` without calling `getPlacePhotos`
- [x] T005 [P] Expose a non-blank Details `photo_reference` in `src/main/java/br/voy/infrastructure/agents/mocks/GooglePlacesAdapterMock.java`
- [x] T006 Create `src/main/java/br/voy/domain/service/ListPhotoFillService.java` (page fill, new-fill quota, budget, persist, `photo_checked_at`, catch Google list exceptions)

## Phase 3: US1 Recommendations list photos

**Goal**: `GET /v1/places/recommendations` returns stored or newly filled list photos for the current page.

**Independent Test**: `MissingListPhotosHttpPostgresTest` with `pageSize=20`

- [x] T007 [US1] Call `ListPhotoFillService` after pagination in `src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java`
- [x] T008 [US1] Write `src/test/java/br/voy/application/controller/MissingListPhotosHttpPostgresTest.java` for C1, C3 page 2, C4, C5, C7, C8, C9

## Phase 4: US2 Discover list photos

**Goal**: Discover fills every current-page row missing a banner; last-resort photos keep #67 quota behavior.

**Independent Test**: `MissingListPhotosDiscoverHttpPostgresTest`

- [x] T009 [US2] Fill every current-page row missing a banner in `src/main/java/br/voy/domain/service/DiscoverPlacesService.java`
- [x] T010 [US2] Delegate `attachPhotos` in `src/main/java/br/voy/domain/service/GoogleFallbackService.java` without extra last-resort quota
- [x] T011 [US2] Write `src/test/java/br/voy/application/controller/MissingListPhotosDiscoverHttpPostgresTest.java` for C2, C3, C4, C6, C7, C8, C9
- [x] T012 [US2] Keep `NearbyV2FallbackHttpPostgresTest` page-photo budget green

## Phase 5: US3 Persist heal and negative cache

**Goal**: `saveIfAbsent` stores list photos on an existing row without a banner; V47 applies on migrated Postgres.

**Independent Test**: `PlacePersistServicePhotoHealPostgresTest`, `V47PhotoCheckedAtMigrationTest`

- [x] T013 [US3] Heal existing rows in `src/main/java/br/voy/domain/service/PlacePersistService.java` using `findAllPlacePhotoById` and skip stored `(place_id, photo_reference)`
- [x] T014 [US3] Write `src/test/java/br/voy/domain/service/PlacePersistServicePhotoHealPostgresTest.java`
- [x] T015 [US3] Write `src/test/java/br/voy/infrastructure/repository/relational/V47PhotoCheckedAtMigrationTest.java`

## Phase 6: Polish

- [x] T016 [P] Extend `GooglePlacesAdapterTest` and `GooglePlacesAdapterMockTest` for Details without gallery
- [x] T017 [P] Write `src/test/java/br/voy/domain/service/ListPhotoFillServiceTest.java`
- [x] T018 Update DiscoverPlacesService constructors in unit/IT helpers that `new` the service
- [x] T019 Add `docs/changes/2026-12-31-missing-list-photos.md`
- [x] T020 Confirm `SearchPlacesService` and `GetPlaceDetailsService` stay out of the diff
- [x] T021 Run `./mvnw clean verify` with `IT_DATASOURCE_*`

## Dependencies

- Phase 2 after Phase 1
- US1–US3 after Phase 2
- US2 fill reuses `ListPhotoFillService` from T006
- Polish after US1–US3

## Parallel opportunities

- T002 with T003
- T005 with T004
- T016 with T017

## Implementation strategy

Schema and mapping first, then fill service, then recommendations, then discover, then persist heal, then `./mvnw clean verify`.
