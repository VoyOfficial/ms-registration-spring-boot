---
type: workitem
id: ISSUE-82
title: Nearby ignora o ranking local-first
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/82
tags: [bug, place, nearby, ranking]
---

# ISSUE-82 — Nearby ignora o ranking local-first

## Objetivo

`GET /v1/places` ordena pela relevância local, como o discover da V2, e devolve `isLocal`/`origin`. O contrato V1 (5 km, token 400) permanece.

## Sessions

- [[2026-12-31-issue-82-nearby-ranking-lean-plan]]
- [[2026-12-31-issue-82-nearby-ranking-lean-checks]]
- [[2026-12-31-issue-82-nearby-ranking-implement]]
- [[2027-01-02-issue-85-pr-102-security-review]]

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-68]]
