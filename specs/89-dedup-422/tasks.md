# Tasks: Dedup resolve devolve 422 em erro de validação

**Input**: `specs/89-dedup-422/plan.md`, `specs/89-dedup-422/checks.md`. Lean: não há `spec.md`, `research.md`, `data-model.md` nem `contracts/`. `.specify/scripts/bash/setup-tasks.sh --json` falhou por ausência de `spec.md`; as tarefas saem do plano e dos checks C1–C11.

**Prerequisites**: plan.md (required), checks.md

**Tests**: obrigatórios. Plano e checks pedem prova HTTP contra Postgres Flyway (`NearbyV2PostgresSupport` / `IT_DATASOURCE_*`). Mockito sozinho não fecha C1/C8.

**Organization**: duas histórias. US1 é o 422 do resolve. US2 é a regressão do restante do contrato.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: pode rodar em paralelo (arquivos diferentes, sem dependência)
- **[Story]**: US1 ou US2
- Caminhos exatos em cada tarefa

## Path Conventions

- Produção: `src/main/java/br/voy/`
- Testes: `src/test/java/br/voy/`
- Docs: `docs/changes/`

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: branch e artefatos já presentes; só conferir o ambiente de prova

- [X] T001 Confirm branch `fix/89-dedup-422` and read `specs/89-dedup-422/plan.md` and `specs/89-dedup-422/checks.md`
- [X] T002 Confirm Postgres IT env (`IT_DATASOURCE_URL`, `IT_DATASOURCE_NO_ADMIN_URL`, `IT_DATASOURCE_USERNAME`, `IT_DATASOURCE_PASSWORD`) and databases `voy_nearby_v2_it` / `voy_login_noadmin`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: o 422 já existe no advice; o furo é só o path de dedup

- [X] T003 Read `src/main/java/br/voy/application/advice/ExceptionHandlerAdvice.java` (`usesUnprocessableValidation`, lista exata, prefixo `/v1/curators/places/`)
- [X] T004 Confirm no Flyway change: do not edit `src/main/resources/db/migration/V1`–`V46` and do not add V47

**Checkpoint**: Foundation ready — user story implementation can begin

---

## Phase 3: User Story 1 - Resolve com corpo inválido responde 422 (Priority: P1) 🎯 MVP

**Goal**: Bean Validation em `POST /v1/admin/places/dedup/{id}/resolve` devolve 422, inclusive na URI de produção e na reprodução da issue sem `X-User-Token`.

**Independent Test**: `./mvnw test -Dtest=DedupResolveValidationHttpPostgresTest#dedupResolveBlankDecisionReturns422,DedupResolveValidationHttpPostgresTest#dedupResolveIssueReproductionReturns422,PlaceDedupAdminControllerTest#blankDecisionReturns422,PlaceDedupAdminControllerTest#blankDecisionWithContextPathReturns422,PlaceDedupAdminControllerTest#prefixedUriWithoutContextPathReturns404`

### Tests for User Story 1

- [X] T005 [P] [US1] Add `dedupResolveBlankDecisionReturns422` in `src/test/java/br/voy/application/controller/DedupResolveValidationHttpPostgresTest.java` covering `{}`, `{"decision":""}` and `{"decision":" "}` with admin JWT, asserting 422, `Validation`, `Validation Error` and `errors.decision`
- [X] T006 [P] [US1] Add `dedupResolveIssueReproductionReturns422` in `src/test/java/br/voy/application/controller/DedupResolveValidationHttpPostgresTest.java` posting `/api/registration/v1/admin/places/dedup/999999999/resolve` with `.contextPath("/api/registration")`, body `{}`, no `X-User-Token`, asserting 422 and `$.path`
- [X] T007 [P] [US1] Add `blankDecisionReturns422`, `blankDecisionWithContextPathReturns422` and `prefixedUriWithoutContextPathReturns404` in `src/test/java/br/voy/application/controller/PlaceDedupAdminControllerTest.java` (context-path proof uses `.contextPath("/api/registration")`)

### Implementation for User Story 1

- [X] T008 [US1] Treat `/v1/admin/places/dedup/` + `/resolve` as 422 in `usesUnprocessableValidation` in `src/main/java/br/voy/application/advice/ExceptionHandlerAdvice.java` after stripping `/api/registration`; keep the existing set and curator prefix; no new handler

**Checkpoint**: US1 independently testable against Flyway Postgres

---

## Phase 4: User Story 2 - Contrato restante permanece (Priority: P2)

**Goal**: 200/401/403/404/409 do resolve, 422 de decisão inválida, 422 das rotas irmãs e 400 de `POST /v1/places` continuam iguais. OpenAPI declara 422 no resolve.

**Independent Test**: `./mvnw test -Dtest=NearbyV2AdminHttpPostgresTest#dedupResolveHttp,DedupResolveValidationHttpPostgresTest#dedupResolveUnknownDecisionReturns422,DedupResolveValidationHttpPostgresTest#dedupResolveUnknownCandidateReturns404,OpenApiDocsSmokeTest`

### Tests for User Story 2

- [X] T009 [P] [US2] Add `dedupResolveUnknownDecisionReturns422` in `src/test/java/br/voy/application/controller/DedupResolveValidationHttpPostgresTest.java` for `{"decision":"NOPE"}` asserting 422 `dedup.decision.invalid`
- [X] T010 [P] [US2] Add `dedupResolveUnknownCandidateReturns404` in `src/test/java/br/voy/application/controller/DedupResolveValidationHttpPostgresTest.java` with admin JWT and valid `MERGE`
- [X] T011 [P] [US2] Keep `dedupResolveHttp` in `src/test/java/br/voy/application/controller/NearbyV2AdminHttpPostgresTest.java` covering 401/403/200/409
- [X] T012 [P] [US2] Add `blankCuratorBodyReturns422` in `src/test/java/br/voy/application/controller/CuratorPlaceControllerTest.java` for `POST /v1/curators/places` with `{}`
- [X] T013 [P] [US2] Assert `responses.422` on `/v1/admin/places/dedup/{id}/resolve` POST in `src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java`
- [X] T014 [P] [US2] Re-run existing 422 proofs: `AuthControllerTest#invalidLoginBodyReturns422`, `UserControllerTest#dontShouldToRegistryUser`, `AdminCuratorControllerTest#invalidCuratorBodyReturns422`, `TripadvisorMappingIT`
- [X] T015 [P] [US2] Re-run `PlaceControllerTest#dontShouldToRegistryRecommendationPlaceWhenToReceiveInvalidRequest` expecting 400

### Implementation for User Story 2

- [X] T016 [US2] Leave `PlaceDedupResolveService`, `DedupResolveRequest`, JWT filters and Tripadvisor mapping untouched

**Checkpoint**: US1 and US2 both hold

---

## Phase 5: Polish & Cross-Cutting Concerns

- [X] T017 Write `docs/changes/2026-12-31-dedup-resolve-validation-422.md` with problem, solution, impact, validation and issue 89
- [X] T018 Confirm `ExceptionHandlerAdvice.java` stays ≤ 1000 lines and production diff has no explanatory comment or javadoc
- [X] T019 Confirm `git diff origin/develop...HEAD -- src/main/resources/db/migration` is empty and `src/main/java` besides the advice and the OpenAPI 422 description of `PlaceDedupAdminController` is unchanged
- [X] T020 Run `./mvnw clean verify` with the IT datasource env vars and record Surefire/Failsafe counts

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: no dependencies
- **Foundational (Phase 2)**: depends on Setup — blocks user stories
- **US1 (Phase 3)**: depends on Foundational
- **US2 (Phase 4)**: depends on T008 (advice change) for OpenAPI/regression of the new 422; T011/T014/T015 can run after T008
- **Polish (Phase 5)**: depends on US1 and US2

### User Story Dependencies

- **US1 (P1)**: after Phase 2; no dependency on US2
- **US2 (P2)**: after T008 so the new 422 is in place; independently testable afterwards

### Within Each User Story

- Tests named in checks.md land with the code
- Advice change before claiming C1/C2
- Postgres IT before claiming C8

### Parallel Opportunities

- T005, T006, T007 after T003
- T009–T015 after T008
- T012, T013, T014, T015 touch different test classes

---

## Parallel Example: User Story 1

```bash
# After T003, write the Postgres and controller proofs together:
Task: "T005 DedupResolveValidationHttpPostgresTest blank decision"
Task: "T006 DedupResolveValidationHttpPostgresTest issue reproduction with contextPath"
Task: "T007 PlaceDedupAdminControllerTest blank body, contextPath and prefixed 404"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Phase 1 + Phase 2
2. US1 tests + T008
3. Run the US1 independent test command against Flyway Postgres

### Incremental Delivery

1. Setup + Foundational
2. US1 → 422 on invalid resolve body
3. US2 → remaining contract and OpenAPI
4. Polish → docs + `./mvnw clean verify`

---

## Notes

- MockMvc proof of the production URI must send `.contextPath("/api/registration")`; without it the dispatcher returns 404
- Issue reproduction has no `X-User-Token` and must still return 422 until #88
- No pull request in this session
