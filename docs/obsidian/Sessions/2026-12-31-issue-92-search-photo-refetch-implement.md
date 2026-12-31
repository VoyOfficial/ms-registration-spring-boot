---
type: session
date: 2026-12-31
workitems: [ISSUE-92]
tags: [session, place, search, photo, implement]
status: in-progress
parent_workitem: [[ISSUE-92]]
parent_session: [[2026-12-31-issue-92-search-photo-refetch-lean-checks]]
---

# Session: Issue 92 — implementação da busca local-first e reuso de foto

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/92-search-photo-refetch` a partir de `171334c`, lendo o plano e os checks já conferidos. Sem pull request e sem `/speckit.verify`.

## Completado

- [x] `specs/92-search-photo-refetch/tasks.md` (T001–T017)
- [x] União local por termo de categoria, skip do Google com página cheia, `textSearchWithoutPhotos`, recarga por `findPlacesByGooglePlaceIds`, foto só da página atual
- [x] `SearchPhotoRefetchHttpPostgresTest` no Postgres migrado
- [x] `./mvnw clean verify`: Surefire 589/0/0/0, Failsafe 60/0/0/2
- [x] Token inválido (#86) e snapshot/paginação (#94) intactos

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/main/java/br/voy/domain/service/SearchPlacesService.java` | União, skip Google, hidratação, attach da página |
| `src/main/java/br/voy/domain/service/PlaceSearchFilterMapper.java` | Termo → `google_types` |
| `src/main/java/br/voy/domain/ports/GooglePlacesPort.java` | `textSearchWithoutPhotos` |
| `src/main/java/br/voy/infrastructure/agents/adapters/GooglePlacesAdapter.java` | Text Search sem foto via `textSearchQuery` |
| `src/main/java/br/voy/infrastructure/agents/mocks/GooglePlacesAdapterMock.java` | Mesmo método no mock |
| `src/main/resources/application.yaml` | `voy.places.search.photo-budget-ms` |
| `src/test/java/br/voy/application/controller/SearchPhotoRefetchHttpPostgresTest.java` | Prova HTTP Postgres |
| `specs/92-search-photo-refetch/tasks.md` | Tasks da implementação |
| `docs/changes/2026-12-31-search-photo-refetch.md` | Registro da mudança |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[Modules/place]]
- [[2026-12-31-issue-92-search-photo-refetch-lean-checks]]

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
