---
type: session
date: 2026-12-20
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, verify]
status: open
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-20-issue-67-rebase-login]]
---

# Session: Issue 67 — close independent verify gaps

## Objetivo

Corrigir os gaps do `/speckit.verify` em `90e783e` com provas no Postgres migrado e HTTP.

## Completado

- [x] Extratos OSM/FSQ OS/Cadastur por URI configurável
- [x] Pares em revisão ocultos; resolve HTTP KEEP_SEPARATE e 409
- [x] Flag `em_observacao` e ordenação HTTP
- [x] Tripadvisor Location ID só como vínculo; fallback 200
- [x] Cobertura vazia não carimba `coverage_verified_at`
- [x] Seis sinais do LocalScore; quota V31; geocode; JSONB; backfill V34
- [x] `./mvnw clean verify` — Surefire 393, Failsafe 31 (2 skipped), BUILD SUCCESS

## Próximo passo

Novo `/speckit.verify` numa sessão que não implementou este código. Sem pull request.
