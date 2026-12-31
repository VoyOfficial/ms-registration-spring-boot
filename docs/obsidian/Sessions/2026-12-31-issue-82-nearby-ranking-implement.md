---
type: session
date: 2026-12-31
workitems: [ISSUE-82]
tags: [session, place, nearby, ranking, implement]
status: in-progress
parent_workitem: [[ISSUE-82]]
parent_session: [[2026-12-31-issue-82-nearby-ranking-lean-checks]]
---

# Session: Issue 82 — implement nearby local ranking

## Objetivo

Rodar `/speckit.tasks` e `/speckit.implement` em `fix/82-nearby-ranking` a partir de `1f4a1b2`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] `GET /v1/places` ordena com `LocalRelevanceComparator` quando `voy.places.v2.nearby-enabled=true`
- [x] `normalizePlace` preserva campos V2
- [x] Token VERSION 3 com ranking ligado; VERSION 2 segue com ranking desligado
- [x] Default de produção `true`; yaml de teste `false`; README com `VOY_PLACES_V2_NEARBY_ENABLED`
- [x] ITs HTTP + Postgres Flyway e `./mvnw clean verify` verde

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/82-nearby-ranking/tasks.md` | Tasks T001–T029 |
| `src/main/java/br/voy/domain/service/GetNearbyPlacesService.java` | Flag, ranking, cursor, campos V2 |
| `src/main/java/br/voy/domain/utils/NearbyPaginationToken.java` | VERSION 3 |
| `src/main/resources/application.yaml` | Default true + env |
| Testes novos de ranking, token, flag e IT HTTP | Provas C1–C13 |

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request.
