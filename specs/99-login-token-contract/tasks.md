# Tasks: Contrato do token no login (Issue #99)

**Input**: `specs/99-login-token-contract/plan.md`, `specs/99-login-token-contract/checks.md`

**Prerequisites**: plan.md (required). Lean flow: no `spec.md`. Stories below come from Criteria 1–10.

**Tests**: Required. Acceptance ITs run against Flyway-migrated Postgres (`IT_DATASOURCE_*`). Mockito/H2 alone does not close C9.

**Organization**: One user story for the login token contract. HTTP production behavior stays `{ "token" }` in the body.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 for the login token contract
- Include exact file paths in descriptions

## Path Conventions

- Single project: `src/main/java/br/voy/`, `src/test/java/br/voy/`

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Confirm the existing login stack; no new module, migration, or type

- [X] T001 Confirm branch `fix/99-login-token-contract` and Landing files in `specs/99-login-token-contract/plan.md`
- [X] T002 Confirm Postgres IT env `IT_DATASOURCE_URL`, `IT_DATASOURCE_NO_ADMIN_URL`, `IT_DATASOURCE_USERNAME`, `IT_DATASOURCE_PASSWORD`
- [X] T003 [P] Confirm no Flyway file under `src/main/resources/db/migration/` will be added or edited

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Keep HTTP issuance unchanged; only OpenAPI text may change on production types

- [X] T004 Leave `AuthController.login` returning `ResponseEntity.ok(new LoginResponse(token))` in `src/main/java/br/voy/application/controller/AuthController.java`
- [X] T005 [P] Do not edit `AdminBootstrap`, `RequireUserAuthenticationFilter`, or `JwtUserAuthenticationConfig`

**Checkpoint**: Foundation ready — contract tests and docs can proceed

---

## Phase 3: User Story 1 - Login returns body token (Priority: P1) 🎯 MVP

**Goal**: Lock the #72 contract: login 200 returns `{ "token" }`; later calls send that value in request header `X-User-Token`

**Independent Test**: `LoginAuthIT#validLoginReturnsTokenWithClaims`, `LoginAuthIT#curatorPlaceAccessFollowsRoleAndActiveFlag`, `LoginAuthApiTokenIT`, `OpenApiDocsSmokeTest`

### Tests for User Story 1

- [X] T006 [US1] Assert login 200 body `token`, claims, no response `X-User-Token`, and no JWT in response `Authorization` in `src/test/java/br/voy/application/controller/AuthAcceptance.java`
- [X] T007 [US1] Assert login 401/422 bodies have no `token` and no response `X-User-Token` in `src/test/java/br/voy/application/controller/AuthAcceptance.java` without changing `invalidLoginAndSignupBodiesReturn422` curator order
- [X] T008 [US1] Keep curator proof on `POST /v1/curators/places` using body `token` resent as request `X-User-Token` in `src/test/java/br/voy/application/controller/AuthAcceptance.java`
- [X] T009 [P] [US1] Assert API-token login 200 body `token` and missing response `X-User-Token` in `src/test/java/br/voy/application/controller/LoginAuthApiTokenIT.java`
- [X] T010 [P] [US1] Assert login 429 has no body `token` and no response `X-User-Token` in `src/test/java/br/voy/application/controller/LoginRateLimitIT.java`
- [X] T011 [P] [US1] Assert controller 200/401/422/429 contract in `src/test/java/br/voy/application/controller/AuthControllerTest.java`
- [X] T012 [P] [US1] Assert OpenAPI login 200 `LoginResponse.token` and no response header `X-User-Token` in `src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java`

### Implementation for User Story 1

- [X] T013 [US1] Clarify login 200 OpenAPI description in `src/main/java/br/voy/application/controller/AuthController.java` without changing the response body
- [X] T014 [P] [US1] Clarify `token` OpenAPI field text in `src/main/java/br/voy/application/controller/response/LoginResponse.java`
- [X] T015 [P] [US1] Clarify API description: body issuance vs request header `X-User-Token` in `src/main/java/br/voy/infrastructure/config/openapi/OpenApiConfig.java`
- [X] T016 [P] [US1] Document the two-step login contract in `README.md` without breaking the env table
- [X] T017 [P] [US1] Document mobile handoff body `token` then request `X-User-Token` in `docs/remote-deploy.md`
- [X] T018 [US1] Record the contract change in `docs/changes/2026-12-31-login-token-contract.md`

**Checkpoint**: User Story 1 is independently testable

---

## Phase 4: Polish & Cross-Cutting Concerns

- [X] T019 Run `./mvnw clean verify` with real Flyway-migrated Postgres
- [X] T020 Confirm `git diff origin/develop...HEAD` stays inside the Landing and shared files change only for the token contract
- [X] T021 Confirm Landing files stay ≤ 1000 lines and production edits have no explanatory comments or javadoc

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies
- **Foundational (Phase 2)**: Depends on Setup — BLOCKS US1
- **User Story 1 (Phase 3)**: Depends on Foundational
- **Polish (Phase 4)**: Depends on US1

### User Story Dependencies

- **User Story 1 (P1)**: Only story. Tests T006–T012 then docs/OpenAPI T013–T018

### Parallel Opportunities

- T003 with T001/T002
- T005 with T004
- T009, T010, T011, T012 after T006–T008 helpers exist
- T014, T015, T016, T017 after T013 description direction is set

---

## Parallel Example: User Story 1

```bash
Task: "Assert API-token login 200 in src/test/java/br/voy/application/controller/LoginAuthApiTokenIT.java"
Task: "Assert login 429 in src/test/java/br/voy/application/controller/LoginRateLimitIT.java"
Task: "Assert controller contract in src/test/java/br/voy/application/controller/AuthControllerTest.java"
Task: "Assert OpenAPI login 200 in src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1 and Phase 2
2. Complete Phase 3 tests and OpenAPI/docs
3. Run `./mvnw clean verify`
4. Stop. Do not open a PR. Next step is `/speckit.verify` in a non-author session

---

## Notes

- Do not emit JWT on the login response header
- `GET /v1/users/{id}` does not close C3
- `LoginMainConfigIT` stays a body-token reader only
- Shared files `AuthAcceptance`, `AuthFlowBase`, `README.md`, `docs/remote-deploy.md` change only for the token contract
