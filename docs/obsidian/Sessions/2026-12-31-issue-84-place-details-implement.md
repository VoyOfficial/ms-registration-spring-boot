---
type: session
date: 2026-12-31
workitems: [ISSUE-84]
tags: [session, bugfix, place, details, implement]
status: in-progress
parent_workitem: [[ISSUE-84]]
parent_session: [[2026-12-31-issue-84-place-details-lean-checks]]
---

# Session: Issue 84 — implement detalhes local-first

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/84-place-details` a partir do plano e checks conferidos em `ef27971`. Sem pull request e sem `/speckit.verify`.

## Completado

- [x] `specs/84-place-details/tasks.md`
- [x] `GetPlaceDetailsService` local-first
- [x] `PlaceDetails.fromLocal`, `id` aditivo, `businessHours` nulo
- [x] OpenAPI do detalhe
- [x] `PlaceDetailsHttpPostgresTest` no Postgres migrado
- [x] Sem migration
- [x] `PlaceControllerTest` ficou no contrato antigo do mock; o 404 real está em `PlaceDetailsHttpPostgresTest` para o gate de duplicação do push

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/domain/service/GetPlaceDetailsService.java` | Lookup local, fallback Google, 404 |
| `src/main/java/br/voy/domain/entity/PlaceDetails.java` | `id` e `fromLocal` |
| `src/main/java/br/voy/application/controller/response/PlaceDetailsResponse.java` | `id` e hours nulo |
| `src/main/java/br/voy/application/controller/PlaceController.java` | OpenAPI |
| `src/test/java/br/voy/application/controller/PlaceDetailsHttpPostgresTest.java` | Prova HTTP Postgres |
| `docs/changes/2026-12-31-place-details-local-first.md` | Registro da mudanca |

## Proximo passo

`/speckit.verify` numa sessao que nao implementou este codigo. Sem pull request.
