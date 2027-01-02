---
type: session
date: 2027-01-01
workitems: [ISSUE-97]
tags: [session, bugfix, place, search, verify-fix]
status: in-progress
parent_workitem: [[ISSUE-97]]
parent_session: [[2026-12-31-issue-97-suspicious-records-fix-r3]]
---

# Session: Issue 97 — fix round 4 do vencedor depois do fantasma

## Objetivo

Corrigir o High da revisão de `244f517`. Se o fantasma já saiu na página só de banco, a página seguinte ainda devolve o vencedor Google que não foi mostrado. Sem pull request.

## Completado

- [x] `shownPlaceIds` bloqueia o próprio id já mostrado e não esconde um sobrevivente ainda não emitido
- [x] Provas unitária e HTTP Postgres com fantasma no top 20 do banco
- [x] `findExistingGooglePlaceIds` sem default vazio na interface
- [x] `./mvnw clean verify` verde

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/domain/service/SearchPlacesService.java` | Vencedor não mostrado volta na página seguinte |
| `src/main/java/br/voy/domain/repository/PlaceRepository.java` | Lookup de ids sem default |
| `src/test/java/br/voy/domain/service/SearchPlacesServiceTest.java` | Fantasma no top 20 do banco |
| `src/test/java/br/voy/application/controller/SearchSuspiciousRecordsHttpPostgresTest.java` | Prova HTTP Postgres do fantasma no top 20 e helpers de página |
| `specs/97-suspicious-records/checks.md` | Prova C4 |
| `docs/changes/2026-12-31-search-suspicious-records.md` | Vencedor depois do fantasma |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão independente. Sem pull request.
