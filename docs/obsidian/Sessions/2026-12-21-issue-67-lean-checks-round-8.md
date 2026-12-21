---
type: session
date: 2026-12-21
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-21-issue-67-lean-checks-coverage-seal]]
---

# Session: Issue 67 — lean-checks round 8

## Objetivo

Rodar `/speckit.lean-checks` na V2 depois do round 8 e alinhar plano, checks, tasks e provas com Terra, timeouts, V42, orcamento de 5 s e o mock adapter.

## Completado

- [x] Plano, checks e tasks passam a citar V42, Tripadvisor Terra com `X-API-Key` e o contexto Google V2
- [x] `V2SchemaMigrationTest` aplica ate V42 e prova o indice unico de `place_photos`
- [x] Provas novas para timeouts V1/V2, pool de 8 threads, orcamento da foto e mock adapter
- [x] `GooglePlacesAdapterMock` declara o pacote `br.voy.infrastructure.agents.mocks`
- [x] `./mvnw clean verify` verde com `IT_DATASOURCE_*`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `plan.md` / `checks.md` / `tasks.md` | V42, Terra, round 8 |
| `V2SchemaMigrationTest` | Migra ate 42 e prova unicidade de foto |
| `PlacesApiClientTimeoutTest` | V1 5s/10s/1 retry; fallback 2s/3s/0 |
| `GoogleFallbackServiceTest` | Pool de 8 e foto dentro do orcamento |
| `GooglePlacesAdapterMockTest` | Nearby sem foto e `fetchListPhoto` |
| `GooglePlacesAdapterMock` | Pacote alinhado ao diretorio |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request.
