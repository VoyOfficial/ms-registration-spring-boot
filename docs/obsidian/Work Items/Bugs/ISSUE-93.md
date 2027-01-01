---
type: workitem
id: ISSUE-93
title: Raio das recomendações passa do range pedido
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/93
tags: [bug, place, recommendations]
---

# ISSUE-93 — Raio das recomendações passa do range pedido

## Objetivo

`GET /v1/places/recommendations` deve devolver só patrocinados dentro do `range` pedido (ou do default 10 km). Porto Alegre com `range=50` não pode receber Gramado a ~80 km.

## Sessions

- [[2026-12-31-issue-93-recommendations-radius-lean-plan]]
- [[2026-12-31-issue-93-recommendations-radius-lean-checks]]
- [[2026-12-31-issue-93-recommendations-radius-implement]]
- [[2026-12-31-issue-93-recommendations-radius-fix-r1]]
- [[2027-01-01-issue-93-recommendations-radius-code-review]]
- [[2027-01-01-issue-93-recommendations-radius-fix-r2]]
- [[2027-01-01-issue-93-recommendations-radius-lean-checks-r2]]

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-66]]
- [[ISSUE-87]]
- [[ISSUE-90]]
- [[Modules/place]]
