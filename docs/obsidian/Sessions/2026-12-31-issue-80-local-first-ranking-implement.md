---
type: session
date: 2026-12-31
workitems: [ISSUE-80]
tags: [session, bugfix, place, nearby, v2, implement]
status: in-progress
parent_workitem: [[ISSUE-80]]
parent_session: [[2026-12-31-issue-80-local-first-ranking-lean-checks]]
---

# Session: Issue 80 — implementação do ranking local-first

## Objetivo

Implementar o Landing de `specs/80-local-first-ranking/plan.md` em `fix/80-local-first-ranking` a partir de `e3e6cea`. Sem pull request.

## Completado

- [x] `VisitPlacePolicy`, `ChainPlaceDetector`, proveniência e ranking ao vivo no discover
- [x] Nearby V1 só com filtro de visita/cidade; ordem por distância intacta
- [x] Recompute zera LocalScore de lugar só-Google
- [x] ITs Postgres `LocalFirstRankingHttpPostgresTest` e `NearbyVisitFilterHttpPostgresTest`
- [x] `./mvnw clean verify` verde: Surefire 586, Failsafe 60, 2 skipped

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/80-local-first-ranking/tasks.md` | Tasks da implementação |
| `src/main/java/br/voy/domain/service/` | Políticas, sinais, comparador e ranking |
| `docs/changes/2026-12-31-local-first-ranking.md` | Registro da mudança |

## Relacionado

- [[ISSUE-80]]
- [[ISSUE-67]]
- [[2026-12-31-issue-80-local-first-ranking-lean-checks]]

## Próximo passo

`/speckit.verify` numa sessão que não escreveu o código. Sem pull request.
