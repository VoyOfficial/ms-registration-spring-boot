# Tasks: Limitar tentativas de login (Issue #73)

**Input**: `specs/73-login-rate-limit/plan.md`, `specs/73-login-rate-limit/checks.md`

**Prerequisites**: plan.md (required). Lean feature: no spec.md; user stories come from plan Flow, Surface, Landing and Criteria C1–C17. Decisions A–G are closed.

**Tests**: mandatory. Postgres + Flyway (`IT_DATASOURCE_*`). In-memory repositories and Mockito-only proofs do not close the issue ITs.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 login email/IP limit, US2 client IP, US3 signup IP cap, US4 persistence/concurrency/docs/isolation

## Phase 1: Setup

- [x] T001 Add Flyway `src/main/resources/db/migration/V46__login_attempt.sql` (`registration.login_attempt`, PK `(scope, attempt_key)`, index on `locked_until`; no secrets)
- [x] T002 [P] Add `voy.security.login-rate-limit.*` and `voy.security.signup-rate-limit.*` defaults in `src/main/resources/application.yaml` and `src/test/resources/application.yaml`
- [x] T003 [P] Add i18n keys `error.auth.too.many.attempts` and `error.auth.signup.too.many.attempts` in `src/main/resources/messages.properties`

## Phase 2: Foundational

- [x] T004 Create `src/main/java/br/voy/domain/ports/LoginAttemptPort.java` (block check, atomic increment, email reset, signup IP; no HTTP)
- [x] T005 [P] Create `src/main/java/br/voy/domain/exception/TooManyLoginAttemptsException.java` and `TooManySignupAttemptsException.java` with retry-after seconds and i18n keys
- [x] T006 [P] Create `src/main/java/br/voy/infrastructure/config/LoginRateLimitProperties.java` and `SignupRateLimitProperties.java` plus enablement in infrastructure config
- [x] T007 Create `src/main/java/br/voy/infrastructure/repository/relational/JdbcLoginAttemptAdapter.java` with one `INSERT ... ON CONFLICT ... DO UPDATE ... RETURNING` per increment, `REQUIRES_NEW` writes
- [x] T008 [P] Create `src/main/java/br/voy/application/controller/ClientIpResolver.java` (`CF-Connecting-IP` else `getRemoteAddr()`; ignore `X-Forwarded-For`)
- [x] T009 Map both 429 exceptions to `Retry-After` in `src/main/java/br/voy/application/advice/ExceptionHandlerAdvice.java`

## Phase 3: US1 Login lockout by email and IP (P1) MVP

**Goal**: After 5 email failures or 20 IP failures in 15 minutes, login returns 429 + `Retry-After`; below the cap stays generic 401; success resets only the email counter.

**Independent Test**: `LoginRateLimitIT` methods for C1–C9 and C13; `LoginServiceTest#blockedLoginSkipsUserLookupAndBcrypt`

- [x] T010 [US1] Change `LoginUseCase` / `LoginService` to accept resolved IP, check lock before user lookup and bcrypt, increment on credential failure, reset only email on success
- [x] T011 [US1] Pass resolved IP from `AuthController` into `LoginUseCase.login`
- [x] T012 [P] [US1] Extend `LoginServiceTest` for lock-before-lookup, failure increment, email-only reset
- [x] T013 [P] [US1] Extend `AuthControllerTest` for 429 + `Retry-After` and the new use-case signature
- [x] T014 [US1] Write `LoginRateLimitIT` covering C1–C9 (short lockout only where expiry must be observed; production defaults otherwise)

## Phase 4: US2 Client IP key (P1)

**Goal**: Key is `CF-Connecting-IP` when present and non-empty, otherwise `getRemoteAddr()`. Leftmost `X-Forwarded-For` never becomes the key.

**Independent Test**: `ClientIpResolverTest` and `LoginRateLimitIT#clientIpPrefersCfConnectingIpAndIgnoresForwardedFor`

- [x] T015 [P] [US2] Write `src/test/java/br/voy/application/controller/ClientIpResolverTest.java`
- [x] T016 [US2] Cover C10 in `LoginRateLimitIT`

## Phase 5: US3 Signup IP cap (P2)

**Goal**: `POST /v1/users` has a separate IP-only cap (default 10). 201/409 increment; 422 does not. Overflow is 429 + `Retry-After` with `error.auth.signup.too.many.attempts`. Login and signup counters stay independent.

**Independent Test**: `SignupRateLimitIT`

- [x] T017 [US3] Change `UserRegistryUseCase` / `UserRegistryService` to take IP, check signup lock before create, increment on 201 and 409 only
- [x] T018 [US3] Pass resolved IP from `UserController.registry` with a minimal signature change (issue #75 also touches this path)
- [x] T019 [P] [US3] Update `UserRegistryServiceTest` and `UserControllerTest` for the new signature and 429
- [x] T020 [US3] Write `SignupRateLimitIT` for C15

## Phase 6: US4 Persistence, concurrency, OpenAPI, isolation (P2)

**Goal**: Counters survive a new Spring context; parallel attempts cannot skip the count; OpenAPI documents 429; existing login ITs stay green with production defaults.

**Independent Test**: `LoginRateLimitConcurrencyIT`, `OpenApiDocsSmokeTest`, `LoginAuthIT`, `LoginAuthApiTokenIT`, `LoginMainConfigIT`

- [x] T021 [US4] Write `LoginRateLimitConcurrencyIT` for C14 against real Postgres
- [x] T022 [US4] Require OpenAPI `responses.429` on login and signup in `OpenApiDocsSmokeTest`
- [x] T023 [US4] Isolate existing ITs: unique emails already exist; clean `registration.login_attempt` (or distinct `CF-Connecting-IP`) so IP 20 / signup 10 do not leak; accept Flyway 46 as latest in `AuthAcceptance`
- [x] T024 [P] [US4] Document properties and 429 contract in `README.md`; write `docs/changes/2026-12-24-login-rate-limit.md`

## Phase 7: Polish

- [x] T025 Confirm no #75 password-policy files, no V1–V45 edits, no secrets, no behavior comments/javadoc, Landing files ≤ 1000 lines
- [x] T026 Run `./mvnw clean verify` with the IT datasource env and keep Surefire/Failsafe green
- [x] T027 Mark `specs/73-login-rate-limit/checks.md` C1–C17 from the proofs; save session notes. Do not open a PR.

## Dependencies

- Phase 1 before Phase 2
- Phase 2 blocks US1–US4
- US1 before US2 IT that shares `LoginRateLimitIT`
- US3 can start after Phase 2; keep `POST /v1/users` edits minimal
- US4 after US1 and US3
- Polish after all stories

## Parallel opportunities

- T002 and T003 after T001 starts
- T005, T006, T008 after T004
- T012 and T013 after T010–T011
- T015 with T014
- T019 with T017–T018
- T024 docs with T021–T023

## Implementation strategy

MVP is US1 (login 429). Then IP key, signup cap, concurrency/OpenAPI/isolation, then `./mvnw clean verify`.
