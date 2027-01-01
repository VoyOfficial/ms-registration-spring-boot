---
type: session
date: 2027-01-01
workitems: [ISSUE-81]
tags: [session, bugfix, place, opendata, review-fix]
status: in-progress
parent_workitem: [[ISSUE-81]]
parent_session: [[2026-12-31-issue-81-open-data-base-fix-r2]]
---

# Session: Issue 81 — fix round 3

## Objetivo

Corrigir o teto de tiles Overpass que descartava São Paulo. Sem pull request.

## Completado

- [x] Ingestão OSM live tile a tile, sem descartar o que já foi baixado
- [x] Default `VOY_OPENDATA_MAX_TILES=48` cobre o bbox de São Paulo (30 tiles) com folga
- [x] Bbox acima do teto persiste os tiles lidos e grava erro parcial
- [x] README e `render.yaml` documentam `VOY_OPENDATA_MAX_TILES`
- [x] `JobCatchUpJobsOffPostgresIT` espera a mesma janela de 10 s do IT fresh

## Relacionado

- [[ISSUE-81]]
- [[2026-12-31-issue-81-open-data-base-fix-r2]]

## Próximo passo

Verify independente. Sem pull request.
