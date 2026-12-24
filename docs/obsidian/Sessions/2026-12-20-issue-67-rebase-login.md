---
type: session
date: 2026-12-20
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, login]
status: open
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-13-issue-67-nearby-local-first]]
---

# Session: Issue 67 — rebase onto login and finish nearby V2

## Objetivo

Rebase `plan/67-v2-nearby-places` onto `develop` after issue #72, reuse `X-User-Token` and role tables, renumber nearby migrations to V26–V32, drop the launch curator seed, and schedule the seven batch jobs behind `VOY_JOBS_ENABLED`.

## Completado

- [x] Rebase onto `origin/develop` (`e0b83ea`) keeping develop JWT, roles, and `registration.curator`
- [x] Nearby migrations V26–V32; V25 remains develop curator/place_curation; V31 seed removed
- [x] `POST/GET /v1/curators/places` require CURATOR role and an active curator row
- [x] `POST /v1/admin/places/dedup/{id}/resolve` requires ADMIN
- [x] Quota upsert uses `ON CONFLICT`; Google fallback catches quota JDBC errors; hotspot reads JSON
- [x] Jobs use `@Scheduled` gated by `voy.jobs.enabled` / `VOY_JOBS_ENABLED` (default off)
- [x] `./mvnw clean verify` — Surefire 383, Failsafe 31 (2 skipped live Places), BUILD SUCCESS

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request nesta branch.
