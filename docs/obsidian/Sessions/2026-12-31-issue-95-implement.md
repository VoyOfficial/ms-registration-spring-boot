---
type: session
date: 2026-12-31
workitems: [ISSUE-95]
tags: [session, place, dedup, implement]
status: in-progress
parent_workitem: [[ISSUE-95]]
parent_session: [[2026-12-31-issue-95-lean-checks]]
---

# Session: Issue 95 — tasks e implementação

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/95-duplicate-places` a partir de `80c0b72`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] `specs/95-duplicate-places/tasks.md`
- [x] Regra genérica de endereço (porta, CEP ignorado, tokens de rua, complemento)
- [x] Matcher publicado inclusive `GOOGLE`; upsert preserva nome; busca oculta absorvido
- [x] Cura assíncrona após ready, só pares da regra de endereço
- [x] `DuplicatePlacesDedupIT` no Postgres Flyway
- [x] `./mvnw clean verify` verde: Surefire 597/0/0/0, Failsafe 68/0/0/2

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
