---
type: session
date: 2026-12-31
workitems: [ISSUE-89]
tags: [session, bugfix, dedup, implement]
status: in-progress
parent_workitem: [[ISSUE-89]]
parent_session: [[2026-12-31-issue-89-dedup-422-lean-checks]]
---

# Session: Issue 89 — implement dedup resolve 422

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/89-dedup-422` a partir do plano e dos checks em `05a713e`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] `git pull --ff-only` até `05a713e`
- [x] `specs/89-dedup-422/tasks.md` (T001–T020). `setup-tasks.sh` pediu `spec.md`; o fluxo Lean usa `plan.md` + `checks.md`
- [x] `usesUnprocessableValidation` reconhece `/v1/admin/places/dedup/` + `/resolve`
- [x] Provas Postgres: `{}`, `decision` vazio, `decision` só espaço, reprodução da issue com `.contextPath("/api/registration")` e sem `X-User-Token`
- [x] `./mvnw clean verify` verde: Surefire 582/0/0/0, Failsafe 60/0/0/2
- [x] Testes do resolve reescritos para o gate jscpd de 7% no range do push; helpers de admin/curador/candidato foram para `NearbyV2HttpPostgresFixture`

## Decisões técnicas

- Path de resolve entra no 422; lista exata e prefixo de curadoria permanecem
- Auth antes da validação continua na #88: reprodução sem JWT devolve 422
- Sem migration

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/application/advice/ExceptionHandlerAdvice.java` | 422 no path de resolve do dedup |
| `src/test/java/br/voy/application/controller/NearbyV2AdminHttpPostgresTest.java` | provas C1–C4 no Postgres Flyway |
| `src/test/java/br/voy/application/controller/NearbyV2HttpPostgresFixture.java` | helpers de admin, curador e candidato pendente |
| `src/test/java/br/voy/application/controller/PlaceDedupAdminControllerTest.java` | 422 e URI com context-path |
| `src/test/java/br/voy/application/controller/CuratorPlaceControllerTest.java` | `{}` continua 422 |
| `src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java` | `responses.422` no resolve |
| `docs/changes/2026-12-31-dedup-resolve-validation-422.md` | registro da mudança de contrato |
| `specs/89-dedup-422/tasks.md` | tarefas da implementação |

## Relacionado

- [[ISSUE-89]]
- [[2026-12-31-issue-89-dedup-422-lean-checks]]
- [[2026-12-31-issue-89-dedup-422-lean-plan]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
