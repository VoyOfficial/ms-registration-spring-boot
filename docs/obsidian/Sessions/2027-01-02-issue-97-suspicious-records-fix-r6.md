---
type: session
date: 2027-01-02
workitems: [ISSUE-97]
tags: [session, bugfix, place, search, verify-fix]
status: in-progress
parent_workitem: [[ISSUE-97]]
parent_session: [[2027-01-02-issue-97-suspicious-records-fix-local-id]]
---

# Session: Issue 97 — rodada 6 do caminho combinado

## Objetivo

Corrigir as regressões do caminho banco+Google apontadas na revisão de `642e530`. Sem PR novo.

## Completado

- [x] Mesmo `googlePlaceId` une banco e Google e conserva a linha persistida
- [x] Hit Google de linha local excluída não volta
- [x] Leftover Google cujo nome não contém a query volta na página seguinte
- [x] `memberGooglePlaceIds` removido
- [x] `./mvnw clean verify` verde

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/domain/service/SearchPlacesService.java` | União por Google id, exclusão do hit e leftover |
| `src/main/java/br/voy/domain/service/SearchDuplicateCollapser.java` | Remove helper morto |
| `src/test/java/br/voy/application/controller/SearchSuspiciousRecordsHttpPostgresTest.java` | Provas HTTP Postgres |
| `specs/97-suspicious-records/plan.md` | Flow e critérios 4, 6 e 9 |
| `specs/97-suspicious-records/checks.md` | Provas C4, C6 e C9 |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão independente. Sem PR novo.
