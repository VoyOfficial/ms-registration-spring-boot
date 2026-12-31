# Tasks: Reset da senha do admin (Issue #83)

**Input**: `specs/83-admin-login/plan.md`, `specs/83-admin-login/checks.md`

**Prerequisites**: plan.md (required). Lean feature: no spec.md; user stories come from plan Flow, Surface, Landing and Criteria C1–C14. Decisions A–J are closed.

**Tests**: mandatory. Postgres + Flyway (`IT_DATASOURCE_*`). Reset ITs use `noAdminUrl()`, seed their own admin and clean up. In-memory repositories and Mockito-only proofs do not close the issue ITs.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 flag-off idempotence, US2 explicit reset, US3 email change, US4 create/missing env with flag on, US5 lockout, docs, isolation

## Phase 1: Setup

- [x] T001 Add `voy.security.admin.password-reset` default `false` in `src/main/resources/application.yaml`
- [x] T002 [P] Declare `JWT_HMAC_SECRET`, `ADMIN_EMAIL`, `ADMIN_INITIAL_PASSWORD` and `ADMIN_PASSWORD_RESET` with `sync: false` in `render.yaml` (names only)

## Phase 2: Foundational

- [x] T003 Add `updateEmail` and `updatePasswordHash` to `src/main/java/br/voy/domain/repository/UserRepository.java` and `src/main/java/br/voy/infrastructure/repository/relational/RelationalUserRepository.java`
- [x] T004 [P] Add lookup of the unique ADMIN user id to `src/main/java/br/voy/domain/repository/RoleRepository.java` and `src/main/java/br/voy/infrastructure/repository/relational/RelationalRoleRepository.java`
- [x] T005 [P] Add `clearEmailLock` to `src/main/java/br/voy/domain/ports/LoginAttemptPort.java` and `src/main/java/br/voy/infrastructure/repository/relational/JdbcLoginAttemptAdapter.java`; leave `resetEmail` unchanged
- [x] T006 Create `src/main/java/br/voy/domain/usecase/ResetAdminCredentialsUseCase.java` and result type returning weak, conflict, reset, unchanged, or no-admin
- [x] T007 Create `src/main/java/br/voy/domain/service/ResetAdminCredentialsService.java` (policy, email conflict, idempotent match, credential write, EMAIL lock clear only when credentials change)

## Phase 3: US1 Flag off keeps stored hash (P1)

**Goal**: With an existing admin and reset flag false, changing `ADMIN_INITIAL_PASSWORD` does not rewrite the hash.

**Independent Test**: `AdminBootstrapPasswordResetFlagOffIT`, `AdminBootstrapPasswordResetDefaultIT`

- [x] T008 [US1] Keep create-only bootstrap in `src/main/java/br/voy/infrastructure/config/security/AdminBootstrap.java` when `voy.security.admin.password-reset` is false
- [x] T009 [US1] Write `src/test/java/br/voy/application/controller/AdminBootstrapPasswordResetFlagOffIT.java` on `noAdminUrl`
- [x] T009b [US1] Write `src/test/java/br/voy/application/controller/AdminBootstrapPasswordResetDefaultIT.java` on `noAdminUrl` against `src/main/resources/application.yaml` with `ADMIN_PASSWORD_RESET` absent

## Phase 4: US2 Explicit password reset (P1) MVP

**Goal**: Flag on rewrites bcrypt 12, login with env credentials returns 200, second run is idempotent, logs stay on `AdminBootstrap` without secrets.

**Independent Test**: `AdminBootstrapPasswordResetIT`, `AdminBootstrapPasswordResetWeakIT`, `ResetAdminCredentialsServiceTest`

- [x] T010 [US2] Call the use case from `AdminBootstrap` when the flag is on; log `ADMIN BOOTSTRAP - ...` from the runner
- [x] T011 [P] [US2] Write `src/test/java/br/voy/domain/service/ResetAdminCredentialsServiceTest.java` including `successClearsOldAndNewEmailLocks`
- [x] T012 [US2] Write `src/test/java/br/voy/application/controller/AdminBootstrapPasswordResetIT.java` for C2, C6, C7 idempotent `login_attempt`, C14
- [x] T013 [P] [US2] Write `src/test/java/br/voy/application/controller/AdminBootstrapPasswordResetWeakIT.java` for C3 and C6

## Phase 5: US3 Admin email change (P1)

**Goal**: Flag on updates the unique ADMIN email; conflict with another user leaves credentials unchanged.

**Independent Test**: `AdminBootstrapPasswordResetEmailIT`, `AdminBootstrapPasswordResetEmailConflictIT`

- [x] T014 [US3] Write `src/test/java/br/voy/application/controller/AdminBootstrapPasswordResetEmailIT.java` covering email change and EMAIL lock clear on the old and new addresses
- [x] T015 [P] [US3] Write `src/test/java/br/voy/application/controller/AdminBootstrapPasswordResetEmailConflictIT.java`

## Phase 6: US4 Flag-on create and missing env (P2)

**Goal**: Flag on still creates one admin when none exists, refuses weak password, and does nothing when email or password is blank.

**Independent Test**: `AdminBootstrapPasswordResetCreateIT`, `AdminBootstrapPasswordResetCreateWeakIT`, `AdminBootstrapPasswordResetMissingEnvIT`, `AdminBootstrapPasswordResetMissingPasswordIT`

- [x] T016 [US4] Write `AdminBootstrapPasswordResetCreateIT`, `AdminBootstrapPasswordResetCreateWeakIT`, `AdminBootstrapPasswordResetMissingEnvIT` and `AdminBootstrapPasswordResetMissingPasswordIT` under `src/test/java/br/voy/application/controller/`

## Phase 7: US5 Lockout, docs, isolation (P2)

**Goal**: Credential write clears EMAIL lock including a live lock; IP lock remains; `resetEmail` still leaves a live EMAIL lock; docs describe production reset.

**Independent Test**: `AdminBootstrapPasswordResetRateLimitIT`, `LoginRateLimitIT#resetEmailDoesNotClearActiveLock`, README / remote-deploy / render.yaml

- [x] T017 [US5] Write `src/test/java/br/voy/application/controller/AdminBootstrapPasswordResetRateLimitIT.java`
- [x] T018 [P] [US5] Document reset in `README.md` and `docs/remote-deploy.md`; write `docs/changes/2026-12-31-admin-password-reset.md`
- [x] T019 [US5] Keep `AdminBootstrapIT`, `AdminBootstrapMissingEnvIT`, `AdminBootstrapWeakPasswordIT`, `AdminBootstrapExistingAdminWeakPasswordIT`, `LoginAuthIT`, `LoginAuthApiTokenIT`, `LoginMainConfigIT` green; do not edit `AuthController` or `LoginResponse`

## Phase 8: Polish

- [x] T020 Confirm no migration, no secrets, no behavior comments/javadoc, Landing files ≤ 1000 lines, `resetEmail` unchanged
- [x] T021 Run `./mvnw clean verify` with the IT datasource env and keep Surefire/Failsafe green
- [x] T022 Mark `specs/83-admin-login/checks.md` C1–C14 from the proofs; save session notes. Do not open a PR.

## Dependencies

- Phase 1 before Phase 2
- Phase 2 before US1–US5
- US2 depends on foundational ports and use case
- US3–US5 depend on US2 bootstrap wiring
- Polish after all stories

## Parallel opportunities

- T002 with T001
- T004 and T005 after T003 starts (different files)
- T011 and T013 after T010
- T015 with T014
- T018 with T017

## Implementation strategy

MVP is US1 + US2: flag off stays create-only; flag on realigns the admin password so login returns 200. Then email, create-with-flag, lockout and docs.
