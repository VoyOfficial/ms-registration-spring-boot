---
type: session
date: 2026-12-23
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-23-issue-67-lean-checks-round-12]]
---

# Session: Issue 67 — lean-checks round 14

## Objetivo

Rodar `/speckit.lean-checks` na V2 depois do round 13 e conferir o sobrevivente publicado, V43, o matcher compartilhado e as provas de C3, C9 e C11.

## Completado

- [x] Lookup exato numa linha nao fundida e nao publicada devolve essa linha para o upsert
- [x] Upsert nao insere outro `google_place_id` quando o id ja esta numa linha absorvida cujo sobrevivente nao publica
- [x] V43 ganhou prova Postgres: movimento, unicidade, segundo absorvido e reexecucao
- [x] V44 segue a cadeia `merged_into_id` ate o sobrevivente sem fusao
- [x] Flag fechado, fallback fechado, fotos da pagina, LocalScore, Terra, timeouts, orcamento de 5 s, V42, teto 450 e contrato V1 seguem cobertos
- [x] `./mvnw clean verify` verde com `IT_DATASOURCE_*`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `PlacePersistService` | Identidade de persistencia no lookup exato |
| `V44__move_chained_merged_google_place_id.sql` | Reparo da cadeia de fusao |
| `V2SchemaMigrationTest` / `PlacePersistServiceTest` / `CurationServiceTest` | Provas V43, V44 e sobrevivente |
| `plan.md` / `checks.md` / `tasks.md` | Round 14 |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request.
