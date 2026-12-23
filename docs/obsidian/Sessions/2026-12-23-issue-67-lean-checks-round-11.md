---
type: session
date: 2026-12-23
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-23-issue-67-lean-checks-round-10]]
---

# Session: Issue 67 — lean-checks round 11

## Objetivo

Rodar `/speckit.lean-checks` na V2 depois do round 11 e alinhar plano, checks, tasks e provas com o casamento da base propria, o empate pelo menor id e o upsert que nao troca um Google id ja gravado.

## Completado

- [x] Criteria 9 e C9 passam a citar skip por Google id ou vinculo, linha mais proxima, empate pelo menor id e upsert que preserva o id gravado
- [x] `tasks.md` ganha a fase do round 11
- [x] Provas Postgres cobrem vinculo Google diferente, empate de distancia, hit aberto que nao troca o id e upsert com id de entrada diferente
- [x] Flag fechado desconhecido, fallback fechado, fotos da pagina, LocalScore, Terra, timeouts, orcamento de 5 s, V42, teto 450 e contrato V1 seguem cobertos
- [x] `./mvnw clean verify` verde com `IT_DATASOURCE_*`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `plan.md` / `checks.md` / `tasks.md` | Round 11 no Criteria, Coverage e tasks |
| `NearbyV2FallbackHttpPostgresTest` | Skip por vinculo, empate, hit aberto |
| `NearbyV2MigratedSchemaTest` | Upsert nao troca Google id gravado |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request.
