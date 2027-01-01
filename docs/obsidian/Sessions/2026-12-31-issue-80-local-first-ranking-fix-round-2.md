---
type: session
date: 2026-12-31
workitems: [ISSUE-80]
tags: [session, bugfix, place, nearby, v2, implement]
status: in-progress
parent_workitem: [[ISSUE-80]]
parent_session: [[2026-12-31-issue-80-local-first-ranking-fix-round-1]]
---

# Session: Issue 80 — fix round 2

## Objetivo

Corrigir o filtro de visita para breadcrumbs FSQ e os itens menores da revisão em `fix/80-local-first-ranking` a partir de `7016a2b`. Sem pull request.

## Completado

- [x] Breadcrumb FSQ conta visita se qualquer segmento for tipo de visita; exclusão de lodging vence
- [x] Acento em `Café` vira `cafe`
- [x] Rótulos em português e tipos OSM `biergarten`, `ice_cream`, `food_court`
- [x] `GoogleFallbackService` injeta `VisitPlacePolicy` só pelo construtor
- [x] `addPending` sem `placeType` morto
- [x] Nearby IT cobre `placeType`
- [x] `./mvnw clean verify` verde: Surefire 590, Failsafe 60, 2 skipped

## Relacionado

- [[ISSUE-80]]
- [[2026-12-31-issue-80-local-first-ranking-fix-round-1]]

## Próximo passo

Nova verificação independente. Sem pull request.
