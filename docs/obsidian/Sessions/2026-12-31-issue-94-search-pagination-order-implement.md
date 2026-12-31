---
type: session
date: 2026-12-31
workitems: [ISSUE-94]
tags: [session, bug, place, search, pagination, implement]
status: in-progress
parent_workitem: [[ISSUE-94]]
parent_session: [[2026-12-31-issue-94-search-pagination-order-lean-checks]]
---

# Session: Issue 94 — implementação da ordem global da busca

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/94-search-pagination-order` a partir de `056be3a`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] `tasks.md` T001–T024
- [x] Snapshot V47, token HMAC da busca, ranking congelado, skip Google com página local cheia, até 3 Text Search sem foto de ranking
- [x] Token inválido/expirado/vínculo/snapshot sumido → 400; token em branco = primeira página
- [x] `./mvnw clean verify` verde: Surefire 587, Failsafe 68 (2 skipped)
- [x] Places live IT verde (`PlacesApiClientIT`)

## Arquivos

Ver o commit de implementação nesta branch.

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
