---
type: session
date: 2027-01-02
workitems: [ISSUE-81]
tags: [session, bugfix, place, opendata, security]
status: in-progress
parent_workitem: [[ISSUE-81]]
parent_session: [[2027-01-01-issue-81-open-data-base-fix-r4]]
---

# Session: Issue 81 — provisionamento autenticado e assíncrono

## Objetivo

Fechar o High do PR #120: discover sem login não cria destino, Overpass sai da request, teto diário de destinos novos. Sem pull request novo.

## Completado

- [x] Destino novo no discover exige JWT de usuário
- [x] Lookup municipal Overpass no `taskExecutor`
- [x] Teto global diário de destinos `osm-*`
- [x] ITs Postgres da recusa, da request sem Overpass síncrono e do teto

## Relacionado

- [[ISSUE-81]]
- [[2027-01-01-issue-81-open-data-base-fix-r4]]

## Próximo passo

Verify independente. Sem pull request novo.
