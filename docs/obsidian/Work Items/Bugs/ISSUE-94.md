---
type: workitem
id: ISSUE-94
title: Paginação da busca reinicia a ordenação por distância
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/94
tags: [bug, place, search, pagination]
---

# ISSUE-94 — Paginação da busca: a página 2 reinicia a ordenação por distância

## Objetivo

`POST /v1/places/search` mantém a ordem global entre páginas. A página 2 continua o ranking da página 1, sem voltar a distâncias menores.

## Plano / Checks

- `specs/94-search-pagination-order/plan.md`
- `specs/94-search-pagination-order/checks.md`

## Sessions

- [[2026-12-31-issue-94-search-pagination-order-lean-plan]]

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-68]]
- [[Modules/place]]
- [[Decisions/008-search-places-hybrid-source]]

## Overlap

- #86 — token inválido em `SearchPlacesService` (não entra neste plano)
- #92 — busca rechama Google e fotos (não entra neste plano)
