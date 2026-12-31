---
type: session
date: 2026-12-31
workitems: [ISSUE-97]
tags: [session, bugfix, place, search, verify-fix]
status: in-progress
parent_workitem: [[ISSUE-97]]
parent_session: [[2026-12-31-issue-97-suspicious-records-fix-r1]]
---

# Session: Issue 97 — fix round 2 da paginação da busca

## Objetivo

Corrigir a regressão de paginação apontada na revisão de `eb01e00`. A página passa a usar `shownPlaceIds`, devolve leftovers antes de avançar o token do Google e não reusa offset de outra lista. Sem pull request.

## Completado

- [x] Página 1 só de banco não chama Google; página 2 devolve o resto do banco e o hit Google
- [x] Página 2 devolve leftovers da página Google 1 e os hits da página Google 2
- [x] Testes de membership da página 2, inclusive HTTP Postgres
- [x] `alreadyStored` consulta `findPlacesByGooglePlaceIds` em lote

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/domain/service/SearchPlacesService.java` | Paginação por ids já mostrados |
| `src/test/java/br/voy/domain/service/SearchPlacesServiceTest.java` | Membership da página 2 |
| `src/test/java/br/voy/application/controller/SearchSuspiciousRecordsHttpPostgresTest.java` | Provas HTTP Postgres da página 2 |
| `docs/changes/2026-12-31-search-suspicious-records.md` | Paginação por leftovers |
| `specs/97-suspicious-records/checks.md` | Provas C4 |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão independente. Sem pull request.
