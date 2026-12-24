---
type: session
date: 2026-12-21
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, owner-decisions]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-20-issue-67-verify-round-3]]
---

# Session: Issue 67 — owner decisions 21/12

## Objetivo

Fechar as cinco decisões do dono no plano, nos checks e no código: zonas OSM, mapeamento Tripadvisor, adapters nativos, selo com uma fonte e `is_chain` na ingestão.

## Completado

- [x] `plan.md` e `checks.md` sem as cinco pendências
- [x] V36 `tourist_hotspot.source` e V37 `place_tripadvisor_mapping`
- [x] `TouristHotspotDerivationJob` como 8º job
- [x] Adapters OSM/FSQ OS/Cadastur leem fixtures nativos
- [x] ITs em Postgres+Flyway para zonas, mapeamento, `is_chain` e selo
- [x] `./mvnw clean verify` — Surefire 406, Failsafe 33 (2 skipped), BUILD SUCCESS

## Próximo passo

Lean-checks desta implementação: [[2026-12-21-issue-67-lean-checks-native-extracts]]. `/speckit.verify` numa sessão independente. Sem pull request.
