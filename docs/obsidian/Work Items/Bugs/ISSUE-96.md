---
type: workitem
id: ISSUE-96
title: Registro de teste em produção Space Adventure Canela
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/96
tags: [bug, place, recommendations, flyway]
---

# ISSUE-96 — Registro de teste em produção: Space Adventure Canela

## Objetivo

Tirar de produção o lugar `ChIJSpaceAdvCanelaTest01` sem editar V21/V22, com migration Flyway nova e prevenção para seed de teste não voltar.

## Origem

Seed `V21__seed_default_recommended_places.sql`. V22 só alonga a janela. Testes usam H2 ou `IT_DATASOURCE_*` local.

## Sessions

- [[2026-12-31-issue-96-lean-plan]]
- [[2026-12-31-issue-96-lean-checks]]
- [[2026-12-31-issue-96-implement]]
- [[2026-12-31-issue-96-merge-survivor-fix]]
- [[2026-12-31-issue-96-seed-survivor-rehome]]
- [[2026-12-31-issue-96-v47-test-helpers]]
- [[2026-12-31-issue-96-code-review-r2]]
- [[2026-12-31-issue-96-conservative-v47]]
- [[2027-01-01-issue-96-google-child-seed]]
- [[2027-01-01-issue-96-v21-identity]]
- [[2027-01-01-issue-96-intact-seed-only]]
- [[2027-01-01-issue-96-no-absorbed-row]]
- [[2027-01-01-issue-96-survivor-helpers]]
- [[2027-01-01-issue-96-api-rpc-privilege-review]]
- [[2027-01-01-issue-96-platform-pattern-review]]
- [[2027-01-01-issue-96-config-template-review]]
- [[2027-01-01-issue-96-code-review-r7]]
- [[2027-01-01-issue-96-lean-checks]]
- [[2027-01-01-issue-96-verify-r7]]
- [[2027-01-02-issue-96-merge-82-85-88]]
- [[2027-01-02-issue-96-security-review]]

## Relacionado

- [[ISSUE-50]]
- [[ISSUE-66]]
- [[Modules/place]]
- [[Decisions/011-nearby-listing-bugs]]

## Plano

- `specs/96-test-record/plan.md`
- `specs/96-test-record/checks.md`
- `specs/96-test-record/tasks.md`
