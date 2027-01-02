# Tasks: Base própria vazia (Issue #81)

**Input**: `specs/81-open-data-base/plan.md`, `specs/81-open-data-base/checks.md`

**Prerequisites**: plan.md (required). Lean feature: no spec.md; user stories come from plan Flow, Surface, Landing and Criteria C1–C14. Decisions A–O are closed.

**Tests**: mandatory. Postgres + Flyway (`IT_DATASOURCE_*`, `voy_nearby_v2_it`). Overpass stubbed locally. In-memory repositories and Mockito-only proofs do not close the issue ITs.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 live OSM bbox ingest, US2 destination provision, US3 FSQ/Cadastur URI-only, US4 catch-up/admin/job_run, US5 health/docs

## Phase 1: Setup

- [x] T001 Add Flyway `src/main/resources/db/migration/V47__job_run.sql` (`registration.job_run`, `registration.job_lock` with `locked_until`; no secrets) and `V48__destination_created_at.sql` (`registration.destination.created_at`)
- [x] T002 [P] Add `voy.opendata.*` live OSM, `voy.opendata.destination-create-daily-max` and `voy.jobs.catch-up-*` / `lock-ttl` in `src/main/resources/application.yaml`; keep sample URIs and set `live-enabled: false` plus `catch-up-enabled: false` in `src/test/resources/application.yaml`
- [x] T003 [P] Add i18n keys `job.unknown`, `job.already.running`, `job.run.missing` in `src/main/resources/messages.properties`

## Phase 2: Foundational

- [x] T004 Create job domain types in `src/main/java/br/voy/domain/entity/JobRun.java`, `JobName.java`, `JobTrigger.java`, `JobRunStatus.java`
- [x] T005 [P] Create `src/main/java/br/voy/domain/ports/JobLockPort.java`, `JobRunnerPort.java`, `OsmAdminBoundaryPort.java` and `src/main/java/br/voy/domain/repository/JobRunRepository.java`
- [x] T006 [P] Create `JobUnknownException`, `JobAlreadyRunningException`, `JobRunMissingException` in `src/main/java/br/voy/domain/exception/`
- [x] T007 Create `JdbcJobRunAdapter` and `JdbcJobLockAdapter` in `src/main/java/br/voy/infrastructure/repository/relational/`
- [x] T008 Persist destination quota on save and keep existing quota on coverage save in `src/main/java/br/voy/infrastructure/repository/relational/RelationalDestinationRepository.java`
- [x] T009 Cap open-data payload with `voy.opendata.max-bytes` in `src/main/java/br/voy/infrastructure/ingestion/FileOpenDataAdapter.java`
- [x] T010 Map job 404/409 in `src/main/java/br/voy/application/advice/ExceptionHandlerAdvice.java`

## Phase 3: US1 Live OSM ingest by destination bbox (P1) MVP

**Goal**: Empty OSM URI + live-enabled persists `origin=OSM` via Overpass bbox `readWithin`. `syncAll` live never calls national `readAll()`. Second run is idempotent.

**Independent Test**: `OpenDataLiveOsmPostgresIT` (stub fails if query has no destination bbox)

- [x] T011 [US1] Implement `OverpassOpenDataClient` and live tile batches in `OsmExtractAdapter`; live `readAll()` returns empty
- [x] T012 [US1] Change `OpenDataIngestionService.syncAll` / `syncSource` so live OSM persists each tile; one destination failure does not abort the rest; bbox above `max-tiles` records a partial error
- [x] T013 [US1] Write `OpenDataLiveOsmPostgresIT`, `OpenDataSaoPauloTilesPostgresIT`, `OpenDataTileCapPartialPostgresIT`, `OverpassOpenDataClientTest` and `FileOpenDataAdapterMaxBytesTest`; keep `NearbyV2OpenDataIngestPostgresTest` green

## Phase 4: US2 Automatic municipal destination (P1)

**Goal**: Coordinate outside every destination provisions OSM `admin_level=8` municipality with default quota. Discover creates a new destination only with user `X-User-Token`; the request does not wait for Overpass. Global daily cap `voy.opendata.destination-create-daily-max` (default 20) counts `osm-*` rows with `created_at` in the last 24 h. OSM failure does not create a destination or 5xx discover. Catch-up provisions at most 20 new municipalities and still respects the daily create cap.

**Independent Test**: `DestinationProvisionServiceTest`, `DestinationProvisionPostgresIT`, `DestinationProvisionCapPostgresIT`

- [x] T014 [US2] Implement `OsmAdminBoundaryAdapter` and `DestinationProvisionService.ensure` (JWT required on discover, async `taskExecutor`, daily cap)
- [x] T015 [US2] Call `ensure` at the start of `DiscoverPlacesService.discover` only; update `DiscoverPlacesServiceTest`, `HardExclusionListsTest`, `DiscoverSnapshotPostgresTest`
- [x] T016 [US2] Write `DestinationProvisionServiceTest`, `DestinationProvisionPostgresIT` and `DestinationProvisionCapPostgresIT`

## Phase 5: US3 FSQ OS and Cadastur stay file-URI only (P1)

**Goal**: Empty FSQ/Cadastur URI downloads nothing and does not break the job. File URI with coordinates still ingests. OSM live alone can stamp coverage.

**Independent Test**: `OpenDataFileUriOffPostgresIT`, `NearbyV2OpenDataIngestPostgresTest`

- [x] T017 [US3] Leave `FsqOsPlacesAdapter` and `CadasturAdapter` returning empty lists when URI is blank; no live dump client
- [x] T018 [US3] Write `OpenDataFileUriOffPostgresIT`

## Phase 6: US4 Catch-up, admin trigger, job_run, lock (P1)

**Goal**: Cron, catch-up and admin record `job_run`. Expired `RUNNING` becomes `FAILED`. Admin POST works with jobs disabled. Catch-up skips Google revalidation.

**Independent Test**: `JobCatchUpPostgresIT`, `JobRunPostgresIT`, `AdminJobControllerTest`, `JobTriggerServiceTest`

- [x] T019 [US4] Implement `JobRunnerAdapter`, `JobPipelineService` (via `JobRunnerPort` only), `JobTriggerService`
- [x] T020 [US4] Record `job_run` from each `*Job.scheduled()`; add `JobCatchUpListener` behind jobs+catch-up flags
- [x] T021 [US4] Add `AdminJobController` with OpenAPI 202/401/403/404/409
- [x] T022 [P] [US4] Write `JobTriggerServiceTest`, `JobPipelineServiceTest`, `AdminJobControllerTest`
- [x] T023 [US4] Write `JobRunPostgresIT` and `JobCatchUpPostgresIT`; keep `JobsSchedulingEnabledTest` / `DisabledTest` green

## Phase 7: US5 Health, startup log, docs (P2)

**Goal**: Health `openData` stays UP and shows origin counts. Startup log reports OFF sources and stale pipeline. README/`render.yaml`/`docs/remote-deploy.md` list the env vars.

**Independent Test**: `OpenDataHealthPostgresIT`; inspection of README, render.yaml, remote-deploy.md

- [x] T024 [US5] Add `OpenDataHealthIndicator` and `OpenDataStartupLogger` (recover stale RUNNING on startup)
- [x] T025 [US5] Write `OpenDataHealthPostgresIT`
- [x] T026 [P] [US5] Document env and Cadastur/FSQ URI requirement in `README.md`, `render.yaml`, `docs/remote-deploy.md`; write `docs/changes/2026-12-31-open-data-base.md`
- [x] T027 [US5] Extend `OpenApiDocsSmokeTest` for `/v1/admin/jobs`

## Phase 8: Polish

- [x] T028 Confirm no V1–V46 edits, no ranking/nearby files, no secrets, no behavior comments/javadoc, Landing files ≤ 1000 lines, domain does not import `infrastructure.job`
- [x] T029 Run `./mvnw clean verify` with IT datasource env and keep Surefire/Failsafe green
- [x] T030 Mark `specs/81-open-data-base/checks.md` from the proofs; save session notes. Do not open a PR. Do not run `/speckit.verify`.

## Dependencies

- Phase 1 before Phase 2
- Phase 2 blocks all user stories
- US1 before US2 ingest assertions; US3 can follow US1
- US4 depends on T001/T007
- US5 depends on US1 and US4
- Polish after all stories

## Parallel opportunities

- T002/T003 after T001
- T005/T006 after T004
- T022 unit tests after T019/T021
- T026 docs after Surface is stable

## Implementation strategy

MVP is US1 (live OSM bbox). Then provision, URI-only FSQ/Cadastur, jobs, health/docs. Validate with `./mvnw clean verify`.
