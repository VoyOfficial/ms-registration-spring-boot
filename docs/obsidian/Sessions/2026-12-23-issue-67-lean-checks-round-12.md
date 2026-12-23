---
type: session
date: 2026-12-23
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-23-issue-67-lean-checks-round-11]]
---

# Session: Issue 67 — lean-checks round 12

## Objetivo

Rodar `/speckit.lean-checks` na V2 depois do round 12 e conferir o casamento da base propria com linha nao publicada, visibilidade nula e carga em lote dos vinculos Google.

## Completado

- [x] Criteria 9 e C9 citam skip de linha nao publicada, `PENDING_REVIEW` e visibilidade nula como publicada
- [x] `tasks.md` ganha a fase do round 12
- [x] `PlacePersistServiceTest` prova skip do gemeo `PENDING_REVIEW`, match com visibilidade nula e `findByPlaceIds` em lote
- [x] Postgres HTTP continua cobrindo gemeo publicado ao lado de `PENDING_REVIEW` mais perto
- [x] Skip por Google id diferente, linha mais proxima, empate pelo menor id, Google id gravado, reload em lote, flag fechado, fotos da pagina, LocalScore, Terra, timeouts, orcamento de 5 s, V42, teto 450 e contrato V1 seguem cobertos
- [x] `./mvnw clean verify` verde com `IT_DATASOURCE_*`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `plan.md` / `checks.md` / `tasks.md` | Round 12 no Criteria, Coverage e tasks |
| `PlacePersistServiceTest` | Skip oculto, visibilidade nula e lote de vinculos |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request.
