---
type: workitem
id: ISSUE-91
title: Nome de lugar do Google acima de 50 caracteres
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/91
tags: [bug, place, flyway]
---

# ISSUE-91 — Nome de lugar do Google acima de 50 caracteres

## Objetivo

`POST /v1/places/search` e os demais persists Google gravam o nome completo. `registration.place.name` deixa de ser `varchar(50)`. Colunas Google com o mesmo risco (`address`, `city`, `contact`, `google_types`) entram na mesma migration V47.

## Sessions

- [[2026-12-31-issue-91-place-name-length-lean-plan]]
- [[2026-12-31-issue-91-place-name-length-lean-checks]]
- [[2026-12-31-issue-91-place-name-length-implement]]

## Modulos

- [[Modules/place]]
