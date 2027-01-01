# Tasks: Deduplicar nomes em idiomas diferentes no mesmo endereço

**Input**: `specs/95-duplicate-places/plan.md`, `specs/95-duplicate-places/checks.md`

**Prerequisites**: plan.md (required). Lean: sem spec.md. Tests required by the plan and checks.

**Tests**: Required. Unit + Failsafe `DuplicatePlacesDedupIT` on Flyway-migrated Postgres.

## Phase 1: Setup

- [x] T001 Confirm branch `fix/95-duplicate-places` and Flyway V1–V46 untouched; no V47
- [x] T002 [P] Add `voy.places.dedup.address-match-meters=50`, `address-exact-match-meters=150` and `heal-on-startup=true` in `src/main/resources/application.yaml`
- [x] T003 [P] Set `voy.places.dedup.heal-on-startup=false` in `src/test/resources/application.yaml`

## Phase 2: Foundational

- [x] T004 Create `PlaceAddressNormalizer` in `src/main/java/br/voy/domain/service/PlaceAddressNormalizer.java`
- [x] T005 Create `AddressDedupRule` in `src/main/java/br/voy/domain/service/AddressDedupRule.java` (distance, category, specific `google_types`)
- [x] T006 Create `PublishedPlaceAddressMatcher` in `src/main/java/br/voy/domain/service/PublishedPlaceAddressMatcher.java`
- [x] T007 Update `DedupCandidateRepository` save-by-id path in `src/main/java/br/voy/domain/repository/DedupCandidateRepository.java` and relational impl
- [x] T008 Filter `mergedIntoId IS NULL` on `findByNameContainingIgnoreCase` in `src/main/java/br/voy/infrastructure/repository/jpa/PlaceJpaRepository.java`

## Phase 3: User Story 1 - Address auto-merge (P1) MVP

**Goal**: Cross-language names at the same street and door number auto-merge when types are compatible: 150 m with a specific type on at least one side, 50 m with category only.

**Independent Test**: `EntityResolutionServiceTest#crossLanguageSameAddressAutoMerges`

- [x] T009 [P] [US1] Unit tests in `src/test/java/br/voy/domain/service/PlaceAddressNormalizerTest.java`
- [x] T010 [P] [US1] Unit tests in `src/test/java/br/voy/domain/service/EntityResolutionServiceTest.java`
- [x] T011 [US1] Apply address rule in `EntityResolutionService.score` in `src/main/java/br/voy/domain/service/EntityResolutionService.java`

## Phase 4: User Story 2 - Persist, incoming, curation (P1)

**Goal**: Fallback, saveIfAbsent, resolveIncoming, and curation do not create a second row.

**Independent Test**: `PlacePersistServiceTest#upsertKeepsStoredNameOnAddressMatch`

- [x] T012 [US2] Address match in `PlacePersistService.findExisting` / upsert / saveIfAbsent in `src/main/java/br/voy/domain/service/PlacePersistService.java`
- [x] T013 [US2] Address match in `CurationService.findExisting` in `src/main/java/br/voy/domain/service/CurationService.java`
- [x] T014 [US2] `resolveIncoming` applies the address rule to each neighbor in `EntityResolutionService.java`
- [x] T015 [P] [US2] Tests in `PlacePersistServiceTest`, `CurationServiceTest`, `PublishedPlaceAddressMatcherTest`, `EntityResolutionFlowTest`

## Phase 5: User Story 3 - Heal, search, KEPT_SEPARATE (P2)

**Goal**: Startup heal is async and address-bounded; search hides absorbed rows; automatic KEPT_SEPARATE reopens by id.

**Independent Test**: `DuplicatePlacesDedupIT`

- [x] T016 [US3] Re-evaluate automatic `KEPT_SEPARATE` updating the existing candidate id in `EntityResolutionService.java`
- [x] T017 [US3] Add `healAddressDuplicates` (search up to 150 m, address rule only) in `EntityResolutionService.java`
- [x] T018 [US3] Create async `DedupHealOnStartup` in `src/main/java/br/voy/infrastructure/config/DedupHealOnStartup.java`
- [x] T019 [US3] Write Failsafe IT `src/test/java/br/voy/application/controller/DuplicatePlacesDedupIT.java`

## Phase 6: Polish

- [x] T020 Run check proofs and `./mvnw clean verify` with `IT_DATASOURCE_*`
- [x] T021 Confirm no production comments/javadoc and no Landing file over 1000 lines
- [x] T022 Mark `specs/95-duplicate-places/checks.md` after proofs

## Dependencies

- Phase 2 before US1–US3
- US1 before US2 (score rule)
- US2 before US3 heal/IT
- Polish after US3

## Implementation Strategy

MVP is US1 address auto-merge. Then persist paths, then heal/search/IT, then `./mvnw clean verify`.
