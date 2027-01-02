---
type: session
date: 2027-01-01
workitems: [ISSUE-81]
tags: [session, bugfix, place, opendata, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-81]]
parent_session: [[2027-01-01-issue-81-open-data-base-fix-r4]]
---

# Session: Issue 81 — lean-checks independente após tiles densos

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/81-open-data-base` em `10342fd`, contra `develop` `6fcf079`. Conferir spec, plano, checks, Landing e provas. Sem pull request.

## Completado

- [x] HEAD `10342fd3fa7de069ec1d66c508f4e069639c5c20` e base `6fcf079` confirmados
- [x] Overpass persiste tile a tile até `max-tiles` 48, sem corte por elementos acumulados; `fetchPlaces` ausente
- [x] ITs Postgres de São Paulo denso e do erro parcial verdes
- [x] V47 só `job_run` / `job_lock`; V1–V46 intactas
- [x] Plano, Landing, Criteria 1/2/5/7/9 e `docs/changes` alinhados ao código
- [x] Provas C1–C14 executadas
- [x] `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 596/0/0/0, Failsafe 75/0/0/2

## Relacionado

- [[ISSUE-81]]
- [[2027-01-01-issue-81-open-data-base-fix-r4]]

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
