---
type: workitem
id: ISSUE-84
title: Detalhes de lugares recomendados não abrem
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/84
tags: [bug, place, details]
---

# ISSUE-84 — Detalhes de lugares recomendados não abrem

## Objetivo

`GET /v1/places/{placeId}` busca primeiro na base local, por id interno ou `googlePlaceId`, e só vai ao Google no miss. Lugar inexistente responde 404, inclusive id numérico.

## Sessions

- [[2026-12-31-issue-84-place-details-lean-plan]]
- [[2026-12-31-issue-84-place-details-lean-checks]]
- [[2026-12-31-issue-84-place-details-implement]]
- [[2026-12-31-issue-84-place-details-fix-r1]]
- [[2026-12-31-issue-84-place-details-review-r2]]

## Relacionado

- [[ISSUE-67]]
- [[Modules/place]]
