---
type: session
date: 2027-01-02
workitems: [ISSUE-97]
tags: [session, bugfix, place, search, verify-fix]
status: in-progress
parent_workitem: [[ISSUE-97]]
parent_session: [[2027-01-01-issue-97-suspicious-records-lean-checks-r4]]
---

# Session: Issue 97 — paginação de lugar local sem Google id

## Objetivo

Corrigir o High do PR #117: a busca só marcava como já mostrado o lugar com `googlePlaceId`. Lugar local sem esse id repetia nas páginas seguintes. Sem PR novo.

## Completado

- [x] `shownPlaceIds` passa a guardar também `local-{id}`
- [x] Página seguinte não repete lugar local sem Google id e devolve resultados novos
- [x] Fantasma continua sem voltar e o vencedor Google ainda não mostrado continua na página seguinte
- [x] Prova HTTP no Postgres migrado pelo Flyway
- [x] `./mvnw clean verify` verde

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/domain/service/SearchPlacesService.java` | Bloqueio por Google id ou id interno |
| `src/main/java/br/voy/domain/service/SearchDuplicateCollapser.java` | Grupo registra `local-{id}` |
| `src/test/java/br/voy/application/controller/SearchSuspiciousRecordsHttpPostgresTest.java` | Página 2 com lugar local sem Google id |
| `src/test/java/br/voy/domain/service/SearchPlacesServiceTest.java` | Mesma prova na unidade |
| `specs/97-suspicious-records/plan.md` | Flow, Criteria 4 e Landing |
| `specs/97-suspicious-records/checks.md` | Prova C4 |
| `specs/97-suspicious-records/tasks.md` | T019 |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão independente. Sem PR novo.
