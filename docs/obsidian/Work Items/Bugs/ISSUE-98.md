---
type: workitem
id: ISSUE-98
title: Lugares sem foto nas recomendações e no discover
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/98
tags: [bug, place, photos, recommendations, discover]
---

# ISSUE-98 — Lugares sem foto nas recomendações e no discover

## Objetivo

As listas `GET /v1/places/recommendations` e `GET /v1/places/discover` devolvem a foto principal quando ela puder ser gravada. O seed V21 e as linhas da página atual sem banner deixam de sair sem `photo`.

## Sessions

- [[2026-12-31-issue-98-missing-photos-lean-plan]]
- [[2026-12-31-issue-98-missing-photos-lean-checks]]
- [[2026-12-31-issue-98-missing-photos-implement]]
- [[2027-01-01-issue-98-missing-photos-fix-round-1]]
- [[2027-01-01-issue-98-missing-photos-lean-checks-independent]]
- [[2027-01-01-issue-98-missing-photos-verify]]
- [[2027-01-01-issue-98-missing-photos-code-review]]

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-59]]
- [[Modules/place]]
- Issue GitHub #92
