---
type: session
date: 2027-01-02
workitems: [ISSUE-88, ISSUE-82]
tags: [session, auth, place, nearby, ranking, merge]
status: in-progress
parent_workitem: [[ISSUE-88]]
parent_session: [[2026-12-31-issue-88-implement]]
---

# Session: Issue 88 — merge do ranking nearby da #82

## Objetivo

Registrar o merge de `fix/82-nearby-ranking` em `fix/88-auth-before-validation`. O commit de merge nao conta como session save.

## Completado

- [x] Merge `8c271b76` (`fix/82-nearby-ranking` into `fix/88-auth-before-validation`)
- [x] Gate 401 da #88 permanece; `GET /v1/places` passa a ordenar com ranking local-first da #82
- [x] Spec, tasks, ITs e sessao de implementacao da #82 entram nesta branch
- [x] PR #101 ja existe neste HEAD

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `GetNearbyPlacesService.java` / `NearbyPaginationToken.java` / `PlaceController.java` | Ranking local, cursor VERSION 3, campos V2 |
| `src/main/resources/application.yaml` | Default `voy.places.v2.nearby-enabled=true` |
| `specs/82-nearby-ranking/` | Plan, checks e tasks |
| Testes HTTP Postgres e unitarios de ranking | Provas C1–C13 da #82 |

## Relacionado

- [[ISSUE-82]]
- [[2026-12-31-issue-82-nearby-ranking-implement]]
- [[2026-12-31-issue-88-implement]]
- [[Modules/place]]

## Proximos passos

- [ ] `/speckit.verify` numa sessao que nao escreveu o codigo da #88 nem da #82
- [ ] Tratar os 2 achados do Bugbot no ranking nearby (cursor local e Google fill)
