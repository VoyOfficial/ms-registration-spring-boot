---
type: workitem
id: ISSUE-87
title: GET /v1/places/recommendations aceita pageSize=0, pageSize negativo e range negativo
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/87
tags: [bug, place, recommendations, validation]
---

# ISSUE-87 — pageSize e range inválidos em recomendações

## Objetivo

`GET /v1/places/recommendations` responde 400 quando `pageSize` é menor que 1 ou `range` é negativo, em vez de cair no valor padrão com 200.

## Sessions

- [[2026-12-31-issue-87-pagesize-range-validation-lean-plan]]
- [[2026-12-31-issue-87-pagesize-range-validation-lean-checks]]
- [[2026-12-31-issue-87-pagesize-range-validation-implement]]

## Modulos

- [[Modules/place]]

## Relacionado

- [[ISSUE-85]]
- [[ISSUE-86]]
- [[ISSUE-90]]
- [[ISSUE-93]]
