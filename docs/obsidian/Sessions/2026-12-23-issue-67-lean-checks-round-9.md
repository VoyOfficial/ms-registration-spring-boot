---
type: session
date: 2026-12-23
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-21-issue-67-lean-checks-round-8]]
---

# Session: Issue 67 — lean-checks round 9

## Objetivo

Rodar `/speckit.lean-checks` na V2 depois do round 9 e alinhar plano, checks, tasks e provas com foto da pagina atual, reabertura, limpeza de LocalScore e arredondamento so no score normalizado.

## Completado

- [x] Criteria 6, 8 e 9 passam a citar arredondamento, limpeza de score, reabertura no upsert/revalidacao e foto so da pagina atual
- [x] `tasks.md` ganha a fase do round 9
- [x] A prova de foto exige ordenacao: o fallback mais perto entra por ultimo na resposta do Google
- [x] A pagina 2 busca a foto so depois do `nextPageToken`
- [x] O upsert reabre uma linha fechada quando o Google informa aberto
- [x] `./mvnw clean verify` verde com `IT_DATASOURCE_*`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `plan.md` / `checks.md` / `tasks.md` | Round 9 no Criteria, Coverage e tasks |
| `NearbyV2FallbackHttpPostgresTest` | Foto depois da ordenacao e da pagina 2 |
| `NearbyV2MigratedSchemaTest` | Upsert reabre `permanently_closed` |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request.
