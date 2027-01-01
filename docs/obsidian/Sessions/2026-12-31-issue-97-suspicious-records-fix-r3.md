---
type: session
date: 2026-12-31
workitems: [ISSUE-97]
tags: [session, bugfix, place, search, verify-fix]
status: in-progress
parent_workitem: [[ISSUE-97]]
parent_session: [[2026-12-31-issue-97-suspicious-records-fix-r2]]
---

# Session: Issue 97 — fix round 3 do colapso na página seguinte

## Objetivo

Corrigir o pré-preenchimento da página de continuação apontado na revisão de `8906bd5`. A página busca o Google quando falta resultado, colapsa banco + Google uma vez e preenche só sobreviventes combinados ainda não mostrados. Sem pull request.

## Completado

- [x] Removido o pré-preenchimento de leftovers do banco antes do colapso combinado
- [x] Página 2 devolve o vencedor Google quando o leftover do banco perde o par
- [x] Provas unitária e HTTP Postgres do par leftover/vencedor
- [x] `alreadyStored` consulta ids Google sem carregar foto principal
- [x] `./mvnw clean verify` verde

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/domain/service/SearchPlacesService.java` | Colapso combinado antes de preencher a página curta |
| `src/main/java/br/voy/domain/repository/PlaceRepository.java` | Lookup de ids Google existentes |
| `src/main/java/br/voy/infrastructure/repository/jpa/PlaceJpaRepository.java` | Query só de `googlePlaceId` |
| `src/main/java/br/voy/infrastructure/repository/relational/RelationalPlaceRepository.java` | Existência sem foto |
| `src/test/java/br/voy/domain/service/SearchPlacesServiceTest.java` | Página 2 com leftover perdedor |
| `src/test/java/br/voy/application/controller/SearchSuspiciousRecordsHttpPostgresTest.java` | Prova HTTP Postgres do leftover perdedor |
| `src/test/java/br/voy/testsupport/MapPlaceRepository.java` | Lookup de ids no fake |
| `specs/97-suspicious-records/checks.md` | Prova C4 |
| `docs/changes/2026-12-31-search-suspicious-records.md` | Colapso na página seguinte |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão independente. Sem pull request.
