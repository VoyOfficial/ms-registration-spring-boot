---
type: session
date: 2026-12-31
workitems: [ISSUE-97]
tags: [session, bugfix, place, search, implement]
status: in-progress
parent_workitem: [[ISSUE-97]]
parent_session: [[2026-12-31-issue-97-suspicious-records-lean-checks]]
---

# Session: Issue 97 — tasks e implementação da busca

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/97-suspicious-records` a partir de `139d5d1`, contra `specs/97-suspicious-records/plan.md` e `checks.md`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] Branch atualizada com `git pull --ff-only` até `139d5d1`
- [x] `tasks.md` gerado a partir do plano Lean (sem `spec.md`)
- [x] Landing implementado: confiança da nota, colapso por sobrevivente, persistência só do hit que não perde, `HardExclusionPolicy` antes de `normalizePlace`
- [x] Provas Surefire + Postgres migrado e `./mvnw clean verify` verdes
- [x] Gate 2: `PlacesApiClientIT` live verde com `PLACES_API_KEY` real

## Desvios

- `/speckit.tasks` tradicional exige `spec.md`; o fluxo Lean desta issue não tem esse arquivo. As tasks saíram de `plan.md` e `checks.md`.
- Smoke HTTP live (`RenderPlacesSmokeIT`) não rodou: não havia API local com mock desligado.

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/97-suspicious-records/tasks.md` | Tasks T001–T018 |
| `src/main/java/br/voy/domain/service/SearchRatingConfidence.java` | Nota ranqueável com volume mínimo |
| `src/main/java/br/voy/domain/service/SearchDuplicateCollapser.java` | Colapso por `matchKey` e raio do sobrevivente |
| `src/main/java/br/voy/domain/service/SearchPlacesService.java` | Ranking, exclusão, colapso, persistência |
| `src/main/java/br/voy/application/controller/request/SearchPlacesRequest.java` | OpenAPI de `ordination` |
| `src/main/resources/application.yaml` | `voy.places.search.*` |
| Testes unitários, `SearchSuspiciousRecordsHttpPostgresTest`, OpenAPI smoke | Provas C1–C16 |
| `docs/changes/2026-12-31-search-suspicious-records.md` | Registro da mudança |

## Relacionado

- [[ISSUE-54]]
- [[ISSUE-67]]
- [[ISSUE-95]]
- [[ISSUE-96]]
- [[ISSUE-98]]
- [[Modules/place]]

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request nesta sessão.
