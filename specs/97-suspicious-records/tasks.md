# Tasks: Registro suspeito na busca (Issue #97)

**Input**: `specs/97-suspicious-records/plan.md`, `specs/97-suspicious-records/checks.md`

**Tests**: obrigatórios. Provas HTTP+Postgres em `*HttpPostgresTest` no Surefire com `IT_DATASOURCE_*`. Sem migration.

**Note**: `/speckit.tasks` tradicional pede `spec.md`; este fluxo Lean usa o plano e os checks aceitos.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

- [x] T001 Add `voy.places.search.min-ratings-for-rank` and `duplicate-radius-meters` defaults in `src/main/resources/application.yaml`

## Phase 2: Foundational

- [x] T002 [P] Create `src/main/java/br/voy/domain/service/SearchRatingConfidence.java`
- [x] T003 [P] Create `src/main/java/br/voy/domain/service/SearchDuplicateCollapser.java`
- [x] T004 [P] Write `src/test/java/br/voy/domain/service/SearchRatingConfidenceTest.java`
- [x] T005 [P] Write `src/test/java/br/voy/domain/service/SearchDuplicateCollapserTest.java`

## Phase 3: US1 Mais avaliados ranks only confident ratings

**Goal**: `Mais avaliados` puts rankable ratings ahead of low-volume ratings, even when the low-volume place is closer.

**Independent Test**: `SearchPlacesServiceTest#mostRatedKeepsHighVolumeAheadOfCloserPerfectLowVolume`

- [x] T006 [US1] Rank confident ratings before unranked places in `src/main/java/br/voy/domain/service/SearchPlacesService.java`
- [x] T007 [US1] Cover C1–C3 and property defaults in `src/test/java/br/voy/domain/service/SearchPlacesServiceTest.java`

## Phase 4: US2 Collapse same-name duplicates within survivor radius

**Goal**: Search returns one published survivor per `matchKey` within 50 m of that survivor; every group `googlePlaceId` is marked shown.

**Independent Test**: `SearchDuplicateCollapserTest` and `SearchSuspiciousRecordsHttpPostgresTest#qaCafePairReturnsOnlyHighVolumeSurvivor`

- [x] T008 [US2] Collapse the eligible search set before offset/pageSize in `src/main/java/br/voy/domain/service/SearchPlacesService.java`
- [x] T009 [US2] Mark every grouped `googlePlaceId` in `shownPlaceIds` in `src/main/java/br/voy/domain/service/SearchPlacesService.java`
- [x] T019 [US2] Mark internal ids as `local-{id}` in `shownPlaceIds` so local places without `googlePlaceId` do not repeat across pages

## Phase 5: US3 Persist Google hits only when they do not lose the group

**Goal**: Skip `saveIfAbsent` only when the Google hit loses to the published survivor; persist winners and unmatched hits.

**Independent Test**: `SearchPlacesServiceTest#googleHitLosingToPublishedSurvivorDoesNotPersist`

- [x] T010 [US3] Persist Google search hits after collapse in `src/main/java/br/voy/domain/service/SearchPlacesService.java`
- [x] T011 [US3] Cover loser skip and winner persist in `src/test/java/br/voy/domain/service/SearchPlacesServiceTest.java`

## Phase 6: US4 Hard exclusion before normalizePlace

**Goal**: Search drops `PENDING_REVIEW`, merged, permanently closed, and invalid-coordinate rows before `normalizePlace`.

**Independent Test**: `SearchPlacesServiceTest#searchAppliesHardExclusionPolicy`

- [x] T012 [US4] Apply `HardExclusionPolicy` before `normalizePlace` in `src/main/java/br/voy/domain/service/SearchPlacesService.java`

## Phase 7: US5 HTTP contract, OpenAPI, migrated Postgres

**Goal**: Keep the search HTTP contract and prove C1/C4/C5/C7/C8/C10 on Flyway-migrated Postgres.

**Independent Test**: `./mvnw test -Dtest=SearchSuspiciousRecordsHttpPostgresTest`

- [x] T013 [US5] Update ordination OpenAPI text in `src/main/java/br/voy/application/controller/request/SearchPlacesRequest.java`
- [x] T014 [US5] Assert ordination schema cites the ratings minimum in `src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java`
- [x] T015 [US5] Write `src/test/java/br/voy/application/controller/SearchSuspiciousRecordsHttpPostgresTest.java`

## Phase 8: Polish

- [x] T016 Write `docs/changes/2026-12-31-search-suspicious-records.md`
- [x] T017 Run Coverage proofs and `./mvnw clean verify` with `IT_DATASOURCE_*`
- [x] T018 Mark `specs/97-suspicious-records/checks.md` after proofs pass

## Dependencies

- Phase 2 after Phase 1
- US1–US4 after Phase 2
- US2 collapse before US3 persist
- US5 after US1–US4
- Polish after US5

## Parallel opportunities

- T002 with T003
- T004 with T005

## Implementation strategy

Foundational confidence + collapser, then wire search ranking/exclusion/persist, then Postgres HTTP proofs, then `./mvnw clean verify`.
