---
type: session
date: 2026-12-24
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-23-issue-67-lean-checks-round-16-independent]]
---

# Session: Issue 67 — merge de develop, eviction no teto e pre-push

## Objetivo

Registrar o trabalho depois do round 16 independente: helpers compartilhados, merge de `develop` (harness #77), pre-push que ignora commits ja em `develop`, e a prova Postgres de eviction no teto de snapshot.

## Completado

- [x] Testes do round 16 passam a reutilizar helpers e perdem setup duplicado
- [x] `plan/67-v2-nearby-places` incorporou `develop` (harness token budget)
- [x] `.githooks/pre-push` nao exige Conventional Commits em SHAs ja ancestrais de `origin/develop`
- [x] `DiscoverSnapshotPostgresTest.capEnforced` grava o primeiro snapshot com TTL menor para a eviction no teto ser a expiracao mais cedo, nao empate de `expires_at`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `NearbyV2Round16HttpPostgresTest` e HTTP Postgres irmaos | Helpers compartilhados |
| `.githooks/pre-push` | Skip de mensagens ja publicadas em `develop` |
| `DiscoverSnapshotPostgresTest` | Primeiro `put` com +30s para eviction por expiry |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request novo; PR #76 ja existe.
