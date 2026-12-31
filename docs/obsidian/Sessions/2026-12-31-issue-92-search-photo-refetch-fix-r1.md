---
type: session
date: 2026-12-31
workitems: [ISSUE-92]
tags: [session, place, search, photo, review-fix]
status: in-progress
parent_workitem: [[ISSUE-92]]
parent_session: [[2026-12-31-issue-92-search-photo-refetch-implement]]
---

# Session: Issue 92 — fix round 1 da prova HTTP de hidratação

## Objetivo

Corrigir o bloqueio do review em `9eb083e`: `incompletePageHydratesStoredGoogleHit` passava mesmo sem `reloadGooglePlaces`. Sem pull request e sem `/speckit.verify`.

## Completado

- [x] Query `HydrateHit` não casa com o nome `Catalog House` e não é token de categoria
- [x] Stub do Google devolve o `googlePlaceId` já gravado sem foto
- [x] Asserções: id local, base64 gravado, `never() fetchListPhoto`
- [x] Sem `reloadGooglePlaces` o teste falha (`expected id` vs `0`)
- [x] Segunda chamada `GoogleHouse` também afirma `never() fetchListPhoto`
- [x] `./mvnw clean verify`: Surefire 589/0/0/0, Failsafe 60/0/0/2

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `src/test/java/br/voy/application/controller/SearchPhotoRefetchHttpPostgresTest.java` | Prova HTTP de reuso do hit Google já gravado |
| `docs/obsidian/Sessions/2026-12-31-issue-92-search-photo-refetch-fix-r1.md` | Sessão deste fix |
| `docs/obsidian/Work Items/Tasks/ISSUE-92.md` | Link da sessão |
| `docs/obsidian/CURRENT_WORK.md` | Próximo passo da #92 |

## Relacionado

- [[ISSUE-54]]
- [[Modules/place]]
- [[2026-12-31-issue-92-search-photo-refetch-implement]]

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
