---
type: session
date: 2027-01-02
workitems: [ISSUE-81]
tags: [session, bugfix, place, opendata, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-81]]
parent_session: [[2027-01-02-issue-81-open-data-base-fix-r5]]
---

# Session: Issue 81 — lean-checks independente após provisionamento autenticado

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/81-open-data-base` em `6d30b937`, contra `develop` `6fcf079`. Conferir plano, checks, tasks, Landing e provas. Sem pull request.

## Completado

- [x] HEAD `6d30b937abf194bc0de8264bbfe87060a4f8a0bf` e base `6fcf079` confirmados
- [x] Discover autenticado exige `X-User-Token`; lookup municipal no `taskExecutor`; teto `VOY_OPENDATA_DESTINATION_CREATE_DAILY_MAX` default 20 em 24 h; V48 `destination.created_at`
- [x] `DestinationProvisionPostgresIT` (4) e `DestinationProvisionCapPostgresIT` (1) verdes no Postgres + Flyway
- [x] Plano, Landing, Criteria 9, `tasks.md` e `docs/remote-deploy.md` alinhados ao código
- [x] Sem alteração em `src/`
- [x] `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 598/0/0/0, Failsafe 78/0/0/2

## Gaps fechados na documentação

- `tasks.md` ainda descrevia provisionamento síncrono, só V47 e sem a IT do teto
- Landing omitia `DestinationModel`, `DestinationJpaRepository`, `countProvisionedSince` e o JWT/`taskExecutor`
- Criteria 9 e C9 não pediam `VOY_OPENDATA_MAX_TILES` nem o teto diário em `docs/remote-deploy.md`

## Relacionado

- [[ISSUE-81]]
- [[2027-01-02-issue-81-open-data-base-fix-r5]]

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
