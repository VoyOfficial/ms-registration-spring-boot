---
type: session
date: 2026-12-31
workitems: [ISSUE-87]
tags: [session, bugfix, place, recommendations, implement]
status: in-progress
parent_workitem: [[ISSUE-87]]
parent_session: [[2026-12-31-issue-87-pagesize-range-validation-lean-checks]]
---

# Session: Issue 87 — implementar validação de pageSize e range

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/87-pagesize-range-validation` a partir de `e8c7405`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] Branch atualizada com `git pull --ff-only` até `e8c7405`
- [x] `tasks.md` derivado do plano lean (o script pede `spec.md`, ausente neste slug)
- [x] `@Validated` + `@Min` / `@DecimalMin` com `message = "{chave}"` em `PlaceController`
- [x] `ConstraintViolationException` vira 400 `DefaultResponse`
- [x] `RecommendedPlacesQueryValidationHttpPostgresTest` com `NearbyV2PostgresSupport.register` e `recreateAndMigrate`
- [x] `./mvnw clean verify` verde: Surefire 589/0/0/0, Failsafe 60/0/0/2
- [x] Gate jscpd do push: helper `badRequest` no advice e IT sem clone acima de 7%

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/application/controller/PlaceController.java` | Validação de `pageSize` e `range`; OpenAPI 400 |
| `src/main/java/br/voy/application/advice/ExceptionHandlerAdvice.java` | Handler 400 de `ConstraintViolationException`; helper `badRequest` |
| `src/main/resources/messages.properties` | Duas chaves i18n |
| `src/test/java/br/voy/application/controller/RecommendedPlacesQueryValidationHttpPostgresTest.java` | Prova HTTP Postgres C1–C4 e C6 |
| `src/test/java/br/voy/infrastructure/config/openapi/OpenApiDocsSmokeTest.java` | 400 cita as chaves novas |
| `docs/changes/2026-12-31-recommendations-pagesize-range-validation.md` | Registro da mudança |
| `specs/87-pagesize-range-validation/tasks.md` | Tasks da implementação |
| `specs/87-pagesize-range-validation/checks.md` | C1–C10 marcados |

## Relacionado

- [[ISSUE-85]]
- [[ISSUE-86]]
- [[ISSUE-90]]
- [[ISSUE-93]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
