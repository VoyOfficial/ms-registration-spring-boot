---
type: workitem
id: ISSUE-95
title: Lugar duplicado no discover — nomes em idiomas diferentes no mesmo endereço
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/95
tags: [bug, place, dedup, v2]
---

# ISSUE-95 — Lugar duplicado no discover de Gramado

## Objetivo

Cada lugar físico aparece uma vez nas listas públicas. Nomes em idiomas diferentes no mesmo endereço com número fundem pela regra genérica de dedup: ≤ 150 m quando há tipo específico compatível, ≤ 50 m na evidência mais fraca. Sem trabalho manual por destino.

## Sessions

- [[2026-12-31-issue-95-lean-plan]]
- [[2026-12-31-issue-95-lean-checks]]
- [[2026-12-31-issue-95-implement]]
- [[2026-12-31-issue-95-review-fixes]]
- [[2026-12-31-issue-95-review-fixes-r2]]
- [[2026-12-31-issue-95-review-fixes-r3]]
- [[2026-12-31-issue-95-distance-rule]]
- [[2027-01-01-issue-95-lean-checks-independent]]
- [[2027-01-01-issue-95-review-r4]]
- [[2027-01-01-issue-95-verify-independent]]

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-80]]
