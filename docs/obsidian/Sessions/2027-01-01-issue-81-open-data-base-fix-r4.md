---
type: session
date: 2027-01-01
workitems: [ISSUE-81]
tags: [session, bugfix, place, opendata, review-fix]
status: in-progress
parent_workitem: [[ISSUE-81]]
parent_session: [[2027-01-01-issue-81-open-data-base-fix-r3]]
---

# Session: Issue 81 — fix round 4

## Objetivo

Impedir que o teto de 2000 elementos corte São Paulo antes do centro. Sem pull request.

## Completado

- [x] Ingestão live percorre todos os tiles até o teto de tiles
- [x] `fetchPlaces` removido; o caminho único é tile a tile
- [x] IT de São Paulo usa stub denso com 250 elementos por tile e exige o lugar no centro

## Relacionado

- [[ISSUE-81]]
- [[2027-01-01-issue-81-open-data-base-fix-r3]]

## Próximo passo

Verify independente. Sem pull request.
