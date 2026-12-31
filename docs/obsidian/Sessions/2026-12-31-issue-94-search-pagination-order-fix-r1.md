---
type: session
date: 2026-12-31
workitems: [ISSUE-94]
tags: [session, bug, place, search, pagination, fix]
status: in-progress
parent_workitem: [[ISSUE-94]]
parent_session: [[2026-12-31-issue-94-search-pagination-order-implement]]
---

# Session: Issue 94 — fix round 1 da paginação da busca

## Objetivo

Corrigir o review independente de `0f870d0` em `fix/94-search-pagination-order`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] Ranking resolve hits do Google em um `findPlacesByGooglePlaceIds`; não chama `findPlaceByGooglePlaceId`
- [x] ITs 400 afirmam a mensagem i18n; mismatch HTTP cobre lat/lng, types e ordination
- [x] `SearchPaginationTokenTest` cobre round-trip, expiry, tamper e binding
- [x] OpenAPI `nextPageToken` da busca usa exemplo do token novo
- [x] Removido o wrapper `mustNotCallGoogleWhenLocalPageFills`
- [x] Extração compartilhada dos adapters de snapshot não feita: mudaria o discover, fora do #94
- [x] `./mvnw clean verify` verde

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
