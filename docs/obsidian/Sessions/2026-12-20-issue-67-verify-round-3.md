---
type: session
date: 2026-12-20
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, verify]
status: open
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-20-issue-67-verify-fixes]]
---

# Session: Issue 67 — verify round 3

## Objetivo

Fechar só os itens da verify round 3 que não dependem de decisão do dono.

## Completado

- [x] Ingestão multi-linha OSM/FSQ OS/Cadastur no Postgres, com rejeição >40 km e idempotência
- [x] Job de LocalScore marca `em_observacao` e o discover ordena por último
- [x] Geocode de linha própria com 0,0 e sem `google_place_id`
- [x] V35 backfill por polígono + 3 km
- [x] `checks.md` sem over-claim; decisões pendentes listadas
- [x] `./mvnw clean verify` — Surefire 399, Failsafe 31 (2 skipped), BUILD SUCCESS

## Próximo passo

Novo `/speckit.verify` numa sessão independente. Sem pull request.
