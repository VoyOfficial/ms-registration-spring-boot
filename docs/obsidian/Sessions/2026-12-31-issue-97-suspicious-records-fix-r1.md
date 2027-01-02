---
type: session
date: 2026-12-31
workitems: [ISSUE-97]
tags: [session, bugfix, place, search, verify-fix]
status: in-progress
parent_workitem: [[ISSUE-97]]
parent_session: [[2026-12-31-issue-97-suspicious-records-implement]]
---

# Session: Issue 97 — fix round 1 do colapso antes da paginação

## Objetivo

Corrigir C4/C5 em `fix/97-suspicious-records` depois do `/speckit.verify` de `52b65bd`, e incorporar o addendum do code review. Sem pull request.

## Completado

- [x] Colapso do conjunto elegível combinado (banco + Google) antes de paginar
- [x] Todo `googlePlaceId` do grupo entra em `shownPlaceIds` na página em que o grupo aparece
- [x] Teste de serviço e prova HTTP Postgres para as duas ordens de hit Google
- [x] Caso HTTP `cafe` com Google stub e o par acentuado
- [x] Override real de `voy.places.search.*` em `SearchSuspiciousRecordsPropertiesHttpPostgresTest`
- [x] `./mvnw clean verify` verde

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/domain/service/SearchPlacesService.java` | Colapso combinado antes da página |
| `src/test/java/br/voy/domain/service/SearchPlacesServiceTest.java` | Regressão da ordem dos hits |
| `src/test/java/br/voy/application/controller/SearchSuspiciousRecordsHttpPostgresTest.java` | Página cruzada e `cafe` via Google |
| `src/test/java/br/voy/application/controller/SearchSuspiciousRecordsPropertiesHttpPostgresTest.java` | Override de propriedades |
| `specs/97-suspicious-records/checks.md` | Provas C4, C5, C11, C13 |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão independente. Sem pull request.
