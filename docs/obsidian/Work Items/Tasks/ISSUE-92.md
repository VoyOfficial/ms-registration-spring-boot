---
type: workitem
id: ISSUE-92
title: Busca chama o Google e baixa as fotos de novo a cada requisição
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/92
tags: [task, place, search, photo]
---

# ISSUE-92 — Busca chama o Google e baixa as fotos de novo a cada requisição

## Objetivo

Quando a base local já enche a página, `POST /v1/places/search` responde do banco, sem Text Search e sem baixar de novo as fotos de lista. `photo` permanece base64 para o app atual.

## Plano / Checks

- `specs/92-search-photo-refetch/plan.md`
- `specs/92-search-photo-refetch/checks.md`

## Sessions

- [[2026-12-31-issue-92-search-photo-refetch-lean-plan]]
- [[2026-12-31-issue-92-search-photo-refetch-lean-checks]]
- [[2026-12-31-issue-92-search-photo-refetch-implement]]
- [[2026-12-31-issue-92-search-photo-refetch-fix-r1]]

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[Modules/place]]
- [[Decisions/008-search-places-hybrid-source]]
- [[Decisions/009-search-reuses-place-response]]
