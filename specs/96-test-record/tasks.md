# Tasks: Registro de teste Space Adventure Canela (Issue #96)

**Input**: `specs/96-test-record/plan.md`, `specs/96-test-record/checks.md`

**Prerequisites**: plan.md (required). Lean feature: no spec.md; user stories come from plan Flow, Surface, Landing and Criteria C1–C22. Decisions A–H are closed. Marlon approved the V47 rule: delete the test seed only when it is intact, not absorbed, with complete V21 identity and no absorbed row. Otherwise only clear the test `google_place_id` and the test Google link, and never retire, delete, or reassign a real row.

**Tests**: mandatory. Postgres + Flyway (`IT_DATASOURCE_*` / `NearbyV2PostgresSupport`). Classes `*Test` run in Surefire. H2, Mockito, or in-memory repositories alone do not close C3–C6.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 Flyway cleanup, US2 HTTP lists, US3 insert guard and isolation

## Phase 1: Setup

- [x] T001 Confirm branch `fix/96-test-record` and that `src/main/resources/db/migration` ends at `V46__login_attempt.sql` on `develop`
- [x] T002 [P] Confirm `IT_DATASOURCE_*` can reach Postgres and `NearbyV2PostgresSupport` uses database `voy_nearby_v2_it`

## Phase 2: Foundational

- [x] T003 Create idempotent `src/main/resources/db/migration/V47__remove_space_adventure_canela_test_place.sql`. Delete the V21 seed only when it still holds `ChIJSpaceAdvCanelaTest01`, is not absorbed, has complete V21 identity, has no absorbed row, and has no source link besides the test Google link. On that clean path, clear `place_source_link`, `place_curation`, `place_tripadvisor_mapping`, and `place_dedup_candidate` (`place_a_id`, `place_b_id`, `place_low_id`, `place_high_id`) of the seed, then delete the seed. In every other case, only delete the Google link `ChIJSpaceAdvCanelaTest01` and null that `google_place_id`. Do not retire, delete, unmerge, or reassign any real row. Do not edit V1–V46. No SQL comments.

## Phase 3: US1 Migration cleanup on Flyway Postgres (P1) MVP

**Goal**: After Flyway, `registration.place` has no `google_place_id = 'ChIJSpaceAdvCanelaTest01'`. The other ten V21 ids remain. On the clean path the intact seed is gone. With any absorbed row, the seed stays PUBLISHED, children stay merged, and only the test id and the test Google link are cleared. That is the accepted trade-off: V47 never retires a real row, so Space Adventure Canela can remain listed in that case. Re-running the V47 SQL succeeds.

**Independent Test**: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest`

- [x] T004 [US1] Write `src/test/java/br/voy/infrastructure/repository/relational/RemoveSpaceAdventureCanelaTestPlaceMigrationTest.java`: `recreateEmpty` + `migrateTo("46")`. Clean path: intact seed with no absorbed row is deleted. C13: `v47KeepsSurvivorThatInheritedTestGoogleId` keeps the real survivor and leaves the absorbed seed PUBLISHED. C14: `v47KeepsPublishedSeedSurvivorWithoutMovingChildLinks`, `v47KeepsPublishedSeedWithGoogleChildMissingGoogleId`, `v47RemovesTestPlaceAndDependents`, and `v47KeepsTwoChildrenOwnDependents` keep the seed PUBLISHED, keep children merged, and only clear the test id and test Google link. C15: `v47KeepsPublishedMergedSeedStillHoldingTestGoogleId` keeps the absorbed seed PUBLISHED. Re-execute V47 SQL. Never retire, delete, unmerge, or reassign a real row.
- [x] T005 [US1] Run `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceMigrationTest` with `IT_DATASOURCE_*`

## Phase 4: US2 HTTP recommendations, nearby, discover (P1)

**Goal**: On Flyway-migrated Postgres, `GET /v1/places/recommendations`, `GET /v1/places`, and `GET /v1/places/discover` at Gramado do not return `ChIJSpaceAdvCanelaTest01`. A discover snapshot that still cites the deleted internal id skips the missing place.

**Independent Test**: `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceHttpPostgresTest`

- [x] T006 [US2] Write `src/test/java/br/voy/application/controller/RemoveSpaceAdventureCanelaTestPlaceHttpPostgresTest.java` with MockMvc against `NearbyV2PostgresSupport`, covering C5 and C6 including snapshot pagination
- [x] T007 [US2] Run `./mvnw test -Dtest=RemoveSpaceAdventureCanelaTestPlaceHttpPostgresTest` with `IT_DATASOURCE_*`

## Phase 5: US3 Guard, Flyway pin, isolation (P2)

**Goal**: A new Flyway file with version > 46 fails the guard only when it INSERTs a `google_place_id` containing `Test`. V47 may cite the historic id in DELETE/WHERE. Fixtures, #84 details, and search stay untouched. `AuthAcceptance` accepts V47 as latest.

**Independent Test**: `./mvnw test -Dtest=FlywayMigrationTestPlaceIdGuardTest`

- [x] T008 [P] [US3] Write `src/test/java/br/voy/infrastructure/repository/relational/FlywayMigrationTestPlaceIdGuardTest.java` for C8
- [x] T009 [US3] Update `src/test/java/br/voy/application/controller/AuthAcceptance.java` so Flyway history still contains 46 and the latest version is 47
- [x] T010 [US3] Confirm `git diff origin/develop...HEAD` leaves V1–V46, `RecommendedPlacesTestData`, issue-31 seed SQL, `GetPlaceDetailsService`, `GetPlaceDetailsServiceTest`, `SearchPlacesService`, and `PlaceController` unchanged

## Phase 6: Polish

- [x] T011 Confirm no explanatory comments or javadoc, no secrets in files, Landing files ≤ 1000 lines
- [x] T012 Run `./mvnw clean verify` with `IT_DATASOURCE_*` and keep Surefire/Failsafe green
- [x] T013 Mark `specs/96-test-record/checks.md` C1–C22 from the proofs. Do not open a PR. Do not run `/speckit.verify`.

## Dependencies

- Phase 1 before Phase 2
- Phase 2 before US1–US3
- US1 before US2 (HTTP needs V47 applied)
- US3 guard can proceed after T003
- Polish after US1–US3

## Parallel opportunities

- T002 with T001
- T008 with T004 after T003
- T006 after T003/T005

## Implementation strategy

MVP is T003–T005: V47 plus the Postgres migration test. Then HTTP proofs, then the insert guard and AuthAcceptance pin. Finish with `./mvnw clean verify`.

## Notes

- Tests land with the behavior. No Red-Green-Refactor loop.
- Postgres in this environment may not be 18; the plan already records that the repo does not pin 18.
- `setup-tasks.sh` needs `.specify/feature.json`; this lean slug has none, so tasks were generated from plan.md and checks.md.
- Lean-checks at `91eee7ee` aligned T003, T004 and T013 with the approved V47 rule.
