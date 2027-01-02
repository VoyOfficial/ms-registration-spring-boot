---
type: workitem
id: ISSUE-86
title: Token de paginação inválido em recomendações e busca
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/86
tags: [bug, place, pagination]
---

# ISSUE-86 — Token de paginação inválido em recomendações e busca

## Objetivo

`GET /v1/places/recommendations` e `POST /v1/places/search` recusam `nextPageToken` presente e inválido com 400, no mesmo contrato do nearby, em vez de devolver 200 com a primeira página.

## Sessions

- [[2026-12-31-issue-86-invalid-page-token-lean-plan]]
- [[2026-12-31-issue-86-invalid-page-token-lean-checks]]
- [[2026-12-31-issue-86-invalid-page-token-implement]]
- [[2027-01-02-issue-86-pr-104]]

## Modulos

- [[Modules/place]]

## Relacionado

- [[ISSUE-68]]
- [[ISSUE-66]]
- [[ISSUE-54]]
