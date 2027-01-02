# Tasks: Autenticar antes de validar o corpo (Issue #88)

**Input**: `specs/88-auth-before-validation/plan.md`, `specs/88-auth-before-validation/checks.md`

**Prerequisites**: plan.md (required). Lean plan: no `spec.md`. Stories derived from Criteria 1–14.

**Tests**: Required. Postgres real + Flyway (`IT_DATASOURCE_*`). Mockito/H2 alone do not close the ITs.

**Organization**: One story for the HTTP gate, then suite alignment, then polish.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 = unauthenticated protected routes return 401 before body validation

## Phase 1: Setup

**Purpose**: Confirm branch, Postgres, and that this issue adds no migration

- [x] T001 Confirm branch `fix/88-auth-before-validation` and `IT_DATASOURCE_*` pointing at local Postgres (`voy_nearby_v2_it`, `voy_login_noadmin`)
- [x] T002 Confirm no Flyway file under `src/main/resources/db/migration/` is added or edited (V1–V46 stay; no V47)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Gate filter and registration. Blocks US1.

- [x] T003 Create `RequireUserAuthenticationFilter` in `src/main/java/br/voy/infrastructure/config/security/RequireUserAuthenticationFilter.java` (OncePerRequestFilter, `ServletRequestPathUtils.pathWithinApplication()`, patterns POST `/v1/admin/curators`, POST|GET `/v1/curators/places`, PUT `/v1/curators/places/*/tripadvisor-mapping`, POST `/v1/admin/places/dedup/*/resolve`, `CurrentUserPort`, 401 `StandardError` + `error.auth.unauthenticated`)
- [x] T004 Register the filter at `Ordered.HIGHEST_PRECEDENCE + 40` in `src/main/java/br/voy/infrastructure/config/security/JwtUserAuthenticationConfig.java`

**Checkpoint**: Unauthenticated calls to protected paths never reach `@Valid`

---

## Phase 3: User Story 1 - 401 before body validation (Priority: P1) 🎯 MVP

**Goal**: Missing or invalid `X-User-Token` on protected routes returns 401 before body validation. Public login/signup stay 422. Role 403 stays after validation.

**Independent Test**: `AuthBeforeValidationIT` on Flyway-migrated Postgres with `REQUIRE_API_TOKEN=true`

### Tests for User Story 1

- [x] T005 [P] [US1] Add `src/test/java/br/voy/infrastructure/config/security/RequireUserAuthenticationFilterTest.java` (context-path, percent-encoded path, public paths skipped, protected path without auth writes 401)
- [x] T006 [US1] Add `src/test/java/br/voy/application/controller/AuthBeforeValidationIT.java` covering C1–C5 and C7–C11: `unauthenticatedInvalidBodiesReturn401`, `invalidJwtWithInvalidBodyReturns401` (expired, bad signature, missing `exp`, wrong `iss`, wrong `aud`, malformed, blank header), `unauthenticated401BodyMatchesValidPayload401`, `listAndDedupWithoutJwtReturn401`, `authenticatedInvalidBodiesKeepValidationStatus`, `publicLoginAndSignupInvalidBodiesStay422`, `missingApiTokenBeatsUserAuthAndValidation`, `wrongRoleInvalidBodyKeepsValidationStatus`, `publicPlaceReadsStayOpenWithoutUserJwt`
- [x] T007 [US1] Edit `src/test/java/br/voy/application/controller/AuthAcceptance.java` so `POST /v1/admin/curators` without token expects 401, and add `unauthenticatedInvalidProtectedBodiesReturn401`
- [x] T008 [US1] Edit `src/test/java/br/voy/application/controller/AuthFlowBase.java` with `@Test unauthenticatedInvalidProtectedBodiesReturn401` for `LoginAuthIT` and `LoginAuthApiTokenIT`

### Implementation for User Story 1

- [x] T009 [US1] Keep `JwtUserAuthenticationFilter`, controllers, services, and `ExceptionHandlerAdvice` unchanged
- [x] T010 [US1] Edit `AdminCuratorControllerTest`, `CuratorPlaceControllerTest`, and `PlaceDedupAdminControllerTest` so 201/200/403/422 send a test JWT; missing token, including invalid body, expects 401

**Checkpoint**: C1–C10 and C14 proofs can run

---

## Phase 4: Polish & Cross-Cutting Concerns

- [x] T011 [P] Write `docs/changes/2026-12-31-auth-before-validation.md`
- [x] T012 Run C6/C14 suites: `LoginAuthIT`, `LoginAuthApiTokenIT`, `LoginMainConfigIT`, `TripadvisorMappingIT`, `CuratorPlaceJwtAuthenticationTest`, `NearbyV2AdminHttpPostgresTest`
- [x] T013 Confirm `git diff origin/develop...HEAD` does not touch `ExceptionHandlerAdvice` or migrations; Landing Java files ≤ 1000 lines; no explanatory comments/javadoc
- [x] T014 Run `./mvnw clean verify` with `IT_DATASOURCE_*`

---

## Dependencies & Execution Order

- Phase 1 before Phase 2
- Phase 2 (T003–T004) blocks US1
- T005 can start after T003
- T006 depends on T003–T004
- T007–T008 depend on T006 method names existing in AuthAcceptance
- T010 depends on T003–T004
- Phase 4 depends on US1

### Parallel Opportunities

- T005 with T006 after T003 (different files)
- T011 with T012 after US1

### Implementation Strategy

MVP is US1: filter + IT proving 401 before validation. Then align existing `@SpringBootTest` classes and run `./mvnw clean verify`.
