---
type: workitem
id: ISSUE-85
title: Latitude fora da faixa em recomendações devolve 404
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/85
tags: [bug, place, recommendations, validation]
---

# ISSUE-85 — Latitude fora da faixa em recomendações devolve 404

## Objetivo

`GET /v1/places/recommendations` com latitude fora de [-90, 90] ou longitude fora de [-180, 180] responde 400, não 404.

## Sessions

- [[2026-12-31-issue-85-latitude-validation-lean-plan]]
- [[2026-12-31-issue-85-latitude-validation-lean-checks]]
- [[2026-12-31-issue-85-latitude-validation-implement]]
- [[2027-01-02-issue-85-pr-102-security-review]]

## Modulos

- [[Modules/place]]

## Relacionado

- [[ISSUE-66]]
